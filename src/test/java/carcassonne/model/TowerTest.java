package carcassonne.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import carcassonne.control.replay.GameRecord;
import carcassonne.control.replay.GameRecord.BuyBack;
import carcassonne.control.replay.GameRecord.TowerFloor;
import carcassonne.control.replay.GameRecord.TowerMeeple;
import carcassonne.control.replay.GameReplay;
import carcassonne.control.state.StateExposingStateMachine;
import carcassonne.control.state.StateManning;
import carcassonne.control.state.StatePlacing;
import carcassonne.model.ai.RuleBasedAI;
import carcassonne.model.grid.GridDirection;
import carcassonne.model.grid.GridSpot;
import carcassonne.model.terrain.TerrainType;
import carcassonne.model.tile.Expansion;
import carcassonne.model.tile.Tile;
import carcassonne.model.tile.TileDistributionPreset;
import carcassonne.model.tile.TileMark;
import carcassonne.model.tile.TileRotation;
import carcassonne.model.tile.TileType;
import carcassonne.model.tile.TowerFoundation;
import carcassonne.settings.GameSettings;
import carcassonne.testutils.TestGame;
import carcassonne.testutils.TestUserInterface;

/**
 * The towers, floors, captures and ransoms of The Tower.
 */
class TowerTest {
    private static final int GRID = 9;

    private static TestGame newGame() {
        TestGame game = new TestGame(false);
        Expansion.TOWER.addTo(game.getSettings().getTileDistribution());
        game.getSettings().setPlayerComputerControlled(false, 0);
        game.getSettings().setPlayerComputerControlled(false, 1);
        game.newRound(2, GRID, GRID);
        return game;
    }

    private static Tile tileAt(TestGame game, int x, int y) {
        return game.getGrid().getSpot(x, y).getTile();
    }

    // a free spot next to the start tile where a tile with fields on all sides fits, with the direction away from the start
    // tile
    private static int[] fieldSpotNextToStart(TestGame game) {
        GridSpot start = game.getGrid().getFoundation();
        Tile field = new Tile(TileType.TowerField);
        for (int[] direction : new int[][] {{0, 1}, {1, 0}, {0, -1}, {-1, 0}}) {
            int x = start.getX() + direction[0];
            int y = start.getY() + direction[1];
            if (game.getGrid().getSpot(x, y).isPlaceable(field, game.getSettings().isAllowingEnclaves())) {
                return new int[] {x, y, direction[0], direction[1]};
            }
        }
        throw new AssertionError("No spot for a tile with fields on every side");
    }

    // puts a monastery with a meeple of the player two tiles away from the start tile, next to the spot that the tower tile
    // takes
    private static Tile monasteryBehind(TestGame game, int[] spot, Player owner) {
        Tile monastery = new Tile(TileType.Monastery);
        game.getGrid().getSpot(spot[0] + spot[2], spot[1] + spot[3]).forcePlacement(monastery);
        monastery.placeMeeple(owner, GridDirection.CENTER, game.getSettings());
        return monastery;
    }

    @Test
    @DisplayName("The expansion is on when its 18 tiles are in the distribution, and only they have a tower foundation")
    void expansionTest() {
        GameSettings settings = new GameSettings();
        assertFalse(settings.isTowerEnabled());
        Expansion.TOWER.addTo(settings.getTileDistribution());
        assertTrue(settings.isTowerEnabled());
        assertEquals(18, Expansion.TOWER.getTiles().values().stream().mapToInt(Integer::intValue).sum());
        for (TileType type : TileType.validTiles()) {
            assertEquals(Expansion.TOWER.getTiles().containsKey(type), type.hasMark(TileMark.TOWER), type.name());
            assertEquals(type.hasMark(TileMark.TOWER), new Tile(type).hasTowerFoundation(), type.name());
        }
        TileDistributionPreset.OFFICIAL_TOWER.applyTo(settings.getTileDistribution());
        assertTrue(settings.isTowerEnabled());
        TileDistributionPreset.OFFICIAL.applyTo(settings.getTileDistribution());
        assertFalse(settings.isTowerEnabled(), "The base game preset leaves the expansion out");
        TileDistributionPreset.OFFICIAL_ALL.applyTo(settings.getTileDistribution());
        assertTrue(settings.isTowerEnabled(), "The preset with all expansions has the tower");
    }

    @Test
    @DisplayName("Every player gets 10 floors with 2 players, 9 with 3, 7 with 4, 6 with 5 and 5 with 6")
    void floorsTest() {
        int[] expected = {0, 0, 10, 9, 7, 6, 5};
        for (int players = 2; players <= GameSettings.MAXIMAL_PLAYERS; players++) {
            assertEquals(expected[players], Tower.floorsPerPlayer(players), players + " players");
            GameSettings settings = new GameSettings();
            Expansion.TOWER.addTo(settings.getTileDistribution());
            Round round = new Round(players, null, null, settings);
            for (int seat = 0; seat < players; seat++) {
                assertEquals(expected[players], round.getPlayer(seat).getTowerFloors(), players + " players, seat " + seat);
            }
        }
        Round plain = new Round(2, null, null, new GameSettings());
        assertEquals(0, plain.getPlayer(0).getTowerFloors(), "Without the expansion there are no floors");
        assertFalse(plain.getPlayer(0).isTowerGame());
    }

    @Test
    @DisplayName("Only followers can be captured: the standard, large and mayor meeple and the wagon")
    void capturableTest() {
        for (MeepleKind kind : MeepleKind.values()) {
            boolean follower = kind == MeepleKind.STANDARD || kind == MeepleKind.LARGE || kind == MeepleKind.MAYOR || kind == MeepleKind.WAGON;
            assertEquals(follower, Tower.isCapturable(kind), kind.name());
        }
    }

    @Test
    @DisplayName("A floor reaches the tower tile and as many tiles as it has floors along its row and column, over empty spots")
    void reachTest() {
        TestGame game = newGame();
        Player first = game.getRound().getPlayer(0);
        Tile tower = new Tile(TileType.TowerField);
        game.getGrid().getSpot(2, 2).forcePlacement(tower);
        tower.addTowerFloor();
        tower.addTowerFloor();
        Tile north = new Tile(TileType.Monastery);
        Tile east = new Tile(TileType.Monastery);
        Tile diagonal = new Tile(TileType.Monastery);
        Tile tooFar = new Tile(TileType.Monastery);
        game.getGrid().getSpot(2, 0).forcePlacement(north);
        game.getGrid().getSpot(4, 2).forcePlacement(east);
        game.getGrid().getSpot(3, 3).forcePlacement(diagonal);
        game.getGrid().getSpot(2, 5).forcePlacement(tooFar);
        for (Tile tile : List.of(north, east, diagonal, tooFar)) {
            tile.placeMeeple(first, GridDirection.CENTER, game.getSettings());
        }
        assertEquals(List.of(new Tower.Capture(2, 0, false), new Tower.Capture(4, 2, false)), Tower.captureTargets(game.getGrid(), tower),
                "The empty spots in between do not stop the tower, the diagonal tile and the far tile are out of reach");
        assertEquals(List.of(), Tower.captureTargets(game.getGrid(), tower, 1), "One floor reaches one tile");
    }

    @Test
    @DisplayName("The meeple on the tower itself and the meeple on a feature of the tower tile can both be captured")
    void towerTileTest() {
        TestGame game = newGame();
        Player first = game.getRound().getPlayer(0);
        Player second = game.getRound().getPlayer(1);
        Tile tower = new Tile(TileType.TowerMonastery);
        game.getGrid().getSpot(4, 2).forcePlacement(tower);
        tower.addTowerFloor();
        tower.placeMeeple(first, GridDirection.CENTER, game.getSettings());
        tower.placeTowerMeeple(second.getMeeple());
        assertEquals(List.of(new Tower.Capture(4, 2, false), new Tower.Capture(4, 2, true)), Tower.captureTargets(game.getGrid(), tower),
                "The feature first, then the tower");
    }

    @Test
    @DisplayName("A captured meeple is held by the captor and is neither in the supply of its owner nor on the board")
    void captureTest() {
        TestGame game = newGame();
        Round round = game.getRound();
        Player first = round.getPlayer(0);
        Player second = round.getPlayer(1);
        Tile monastery = new Tile(TileType.Monastery);
        game.getGrid().getSpot(4, 2).forcePlacement(monastery);
        monastery.placeMeeple(second, GridDirection.CENTER, game.getSettings());
        Tile tower = new Tile(TileType.TowerField);
        game.getGrid().getSpot(4, 3).forcePlacement(tower);
        tower.addTowerFloor();
        assertEquals(GameSettings.MAXIMAL_MEEPLES - 1, second.getFreeMeeples());

        Tower.Outcome outcome = Tower.capture(game.getGrid(), new Tower.Capture(4, 2, false), first);

        assertEquals(new Prisoner(second, MeepleKind.STANDARD), outcome.captured());
        assertEquals(List.of(), outcome.releases());
        assertEquals(List.of(new Prisoner(second, MeepleKind.STANDARD)), first.getPrisoners());
        assertNull(monastery.getMeeple());
        assertEquals(GameSettings.MAXIMAL_MEEPLES - 1, second.getFreeMeeples(), "The meeple does not come back");
        assertTrue(second.getPlacedMeeples().isEmpty());
    }

    @Test
    @DisplayName("A player who captures an own meeple puts it back into the supply")
    void ownMeepleTest() {
        TestGame game = newGame();
        Player first = game.getRound().getPlayer(0);
        Tile monastery = new Tile(TileType.Monastery);
        game.getGrid().getSpot(4, 2).forcePlacement(monastery);
        monastery.placeMeeple(first, GridDirection.CENTER, game.getSettings());
        Tower.Outcome outcome = Tower.capture(game.getGrid(), new Tower.Capture(4, 2, false), first);
        assertEquals(List.of(new Tower.Release(first, new Prisoner(first, MeepleKind.STANDARD))), outcome.releases());
        assertEquals(List.of(), first.getPrisoners());
        assertEquals(GameSettings.MAXIMAL_MEEPLES, first.getFreeMeeples());
    }

    @Test
    @DisplayName("If the owner holds a meeple of the captor, the two meeples are exchanged at once")
    void exchangeTest() {
        TestGame game = newGame();
        Player first = game.getRound().getPlayer(0);
        Player second = game.getRound().getPlayer(1);
        // the first player holds a meeple of the second player
        first.addPrisoner(new Prisoner(second, MeepleKind.STANDARD));
        second.giveUpToCaptivity(MeepleKind.STANDARD);
        // and the second player captures a meeple of the first player
        Tile monastery = new Tile(TileType.Monastery);
        game.getGrid().getSpot(4, 2).forcePlacement(monastery);
        monastery.placeMeeple(first, GridDirection.CENTER, game.getSettings());

        Tower.Outcome outcome = Tower.capture(game.getGrid(), new Tower.Capture(4, 2, false), second);

        assertEquals(2, outcome.releases().size());
        assertEquals(List.of(), first.getPrisoners());
        assertEquals(List.of(), second.getPrisoners());
        assertEquals(GameSettings.MAXIMAL_MEEPLES, first.getFreeMeeples(), "Both meeples are back in the supplies");
        assertEquals(GameSettings.MAXIMAL_MEEPLES, second.getFreeMeeples());
    }

    @Test
    @DisplayName("An exchange gives the captor back the most valuable meeple, which is the large one before the standard one")
    void exchangeValueTest() {
        TestGame game = newGame();
        Player first = game.getRound().getPlayer(0);
        Player second = game.getRound().getPlayer(1);
        second.grantLargeMeeple();
        second.giveUpToCaptivity(MeepleKind.LARGE);
        second.giveUpToCaptivity(MeepleKind.STANDARD);
        first.addPrisoner(new Prisoner(second, MeepleKind.STANDARD));
        first.addPrisoner(new Prisoner(second, MeepleKind.LARGE));
        Tile monastery = new Tile(TileType.Monastery);
        game.getGrid().getSpot(4, 2).forcePlacement(monastery);
        monastery.placeMeeple(first, GridDirection.CENTER, game.getSettings());
        Tower.capture(game.getGrid(), new Tower.Capture(4, 2, false), second);
        assertEquals(List.of(new Prisoner(second, MeepleKind.STANDARD)), first.getPrisoners(), "The large meeple was exchanged");
        assertEquals(List.of(), second.getPrisoners());
    }

    @Test
    @DisplayName("The ransom is 3 points from the owner to the holder, and nothing happens without the points or the prisoner")
    void ransomTest() {
        TestGame game = newGame();
        Round round = game.getRound();
        Player first = round.getPlayer(0);
        Player second = round.getPlayer(1);
        second.addPrisoner(new Prisoner(first, MeepleKind.STANDARD));
        first.giveUpToCaptivity(MeepleKind.STANDARD);
        first.addPoints(2, TerrainType.FIELDS);
        assertEquals(List.of(new Tower.Ransom(second, MeepleKind.STANDARD)), Tower.ransoms(round, first));
        assertFalse(round.buyBack(second, MeepleKind.STANDARD), "Two points are not enough");
        first.addPoints(3, TerrainType.FIELDS);
        assertFalse(round.buyBack(first, MeepleKind.STANDARD), "The player does not hold an own meeple");
        assertFalse(round.buyBack(second, MeepleKind.LARGE), "The jailer holds no large meeple");

        assertTrue(round.buyBack(second, MeepleKind.STANDARD));

        assertEquals(2, first.getScore());
        assertEquals(3, second.getScore());
        assertEquals(List.of(), second.getPrisoners());
        assertEquals(GameSettings.MAXIMAL_MEEPLES, first.getFreeMeeples());
        assertEquals(List.of(), Tower.ransoms(round, first));
    }

    @Test
    @DisplayName("A floor is built instead of a meeple, takes one floor from the player and ends the turn")
    void buildFloorTest() {
        TestGame game = newGame();
        Round round = game.getRound();
        Player first = round.getPlayer(0);
        int[] spot = fieldSpotNextToStart(game);
        game.placeTile(TileType.TowerField, TileRotation.UP, spot[0], spot[1]);
        assertEquals(StateManning.class, game.getState());

        game.state().placeTower(spot[0] + 5, spot[1], false); // no tile there
        assertEquals(StateManning.class, game.getState());
        assertEquals(10, first.getTowerFloors());
        game.state().placeTower(game.getGrid().getFoundation().getX(), game.getGrid().getFoundation().getY(), false); // the start tile has no tower
        assertEquals(StateManning.class, game.getState());

        game.state().placeTower(spot[0], spot[1], false);

        assertEquals(1, tileAt(game, spot[0], spot[1]).getTowerFloors());
        assertEquals(9, first.getTowerFloors());
        assertEquals(StatePlacing.class, game.getState(), "Nothing is in reach, so the turn is over");
        assertEquals(round.getPlayer(1), round.getActivePlayer());
        assertEquals(new TowerFloor(spot[0], spot[1], null), game.getRecord().decisions().getLast());
    }

    @Test
    @DisplayName("A player builds only with the floors that are left")
    void floorSupplyTest() {
        TestGame game = newGame();
        Round round = game.getRound();
        int[] spot = fieldSpotNextToStart(game);
        Tile tower = new Tile(TileType.TowerField);
        game.getGrid().getSpot(spot[0], spot[1]).forcePlacement(tower);
        Player first = round.getPlayer(0);
        first.setTowerFloors(0);
        int[] other = {spot[0] + spot[2], spot[1] + spot[3]};
        game.placeTile(TileType.Monastery, TileRotation.UP, other[0], other[1]);
        game.state().placeTower(spot[0], spot[1], false);
        assertEquals(0, tower.getTowerFloors(), "The player has no floor left");
        assertEquals(StateManning.class, game.getState());
        first.setTowerFloors(1);
        game.state().placeTower(spot[0], spot[1], false);
        assertEquals(1, tower.getTowerFloors());
        assertEquals(StatePlacing.class, game.getState());
        game.placeTileWithoutMeeple(TileType.Monastery, TileRotation.UP, other[0] + spot[2], other[1] + spot[3]); // second player
        assertEquals(first, round.getActivePlayer());
        assertEquals(0, first.getTowerFloors());
    }

    @Test
    @DisplayName("A human who built a floor chooses the meeple to capture by clicking its tile, and then the turn ends")
    void humanCaptureTest() {
        TestGame game = newGame();
        Round round = game.getRound();
        Player first = round.getPlayer(0);
        Player second = round.getPlayer(1);
        int[] spot = fieldSpotNextToStart(game);
        Tile monastery = monasteryBehind(game, spot, second);
        game.placeTile(TileType.TowerField, TileRotation.UP, spot[0], spot[1]);

        game.state().placeTower(spot[0], spot[1], false);

        assertEquals(StateManning.class, game.getState(), "The player has to choose");
        assertEquals(first, round.getActivePlayer());
        game.state().placeTile(spot[0], spot[1]); // a tile with nothing to capture
        assertEquals(StateManning.class, game.getState());
        game.state().placeTower(spot[0], spot[1], false); // no second floor while choosing
        assertEquals(1, tileAt(game, spot[0], spot[1]).getTowerFloors());
        game.state().placeMeeple(GridDirection.CENTER); // and no meeple either
        assertEquals(StateManning.class, game.getState());

        game.state().placeTile(spot[0] + spot[2], spot[1] + spot[3]);

        assertEquals(StatePlacing.class, game.getState());
        assertEquals(second, round.getActivePlayer());
        assertNull(monastery.getMeeple());
        assertEquals(List.of(new Prisoner(second, MeepleKind.STANDARD)), first.getPrisoners());
        assertEquals(GameSettings.MAXIMAL_MEEPLES - 1, second.getFreeMeeples());
        assertEquals(new TowerFloor(spot[0], spot[1], new Tower.Capture(spot[0] + spot[2], spot[1] + spot[3], false)),
                game.getRecord().decisions().getLast());
    }

    @Test
    @DisplayName("On a tile with a meeple on a feature and one on its tower, a click takes the first and the tower choice the second")
    void twoMeeplesOnOneTileTest() {
        for (boolean onTower : new boolean[] {false, true}) {
            TestGame game = newGame();
            Round round = game.getRound();
            Player first = round.getPlayer(0);
            Player second = round.getPlayer(1);
            int[] spot = fieldSpotNextToStart(game);
            int[] both = {spot[0] + spot[2], spot[1] + spot[3]};
            Tile tile = new Tile(TileType.TowerMonastery);
            game.getGrid().getSpot(both[0], both[1]).forcePlacement(tile);
            tile.placeMeeple(second, GridDirection.CENTER, game.getSettings());
            tile.addTowerFloor();
            tile.placeTowerMeeple(second.getMeeple());
            game.placeTile(TileType.TowerField, TileRotation.UP, spot[0], spot[1]);
            game.state().placeTower(spot[0], spot[1], false);
            assertEquals(StateManning.class, game.getState(), "The player has two meeples to choose from");

            if (onTower) {
                game.state().chooseCapture(both[0], both[1], true);
            } else {
                game.state().placeTile(both[0], both[1]);
            }

            assertEquals(StatePlacing.class, game.getState());
            assertEquals(onTower, tile.getTowerMeeple() == null, "The meeple on the tower was taken only by the tower choice");
            assertEquals(!onTower, tile.getMeeple() == null, "The meeple on the feature was taken only by the click");
            assertEquals(List.of(new Prisoner(second, MeepleKind.STANDARD)), first.getPrisoners());
        }
    }

    @Test
    @DisplayName("The tower choice does nothing outside of a capture, and not for a meeple that is not in reach")
    void captureChoiceIgnoredTest() {
        TestGame game = newGame();
        int[] spot = fieldSpotNextToStart(game);
        game.placeTile(TileType.TowerField, TileRotation.UP, spot[0], spot[1]);
        game.state().chooseCapture(spot[0], spot[1], true);
        assertEquals(StateManning.class, game.getState());
        assertEquals(0, tileAt(game, spot[0], spot[1]).getTowerFloors());
        game.state().placeTower(spot[0], spot[1], false);
        assertEquals(StatePlacing.class, game.getState(), "Nothing was in reach, so the floor ended the turn");
    }

    @Test
    @DisplayName("The capture can be skipped: the floor stays and the meeple is not captured")
    void skipCaptureTest() {
        TestGame game = newGame();
        Round round = game.getRound();
        Player second = round.getPlayer(1);
        int[] spot = fieldSpotNextToStart(game);
        Tile monastery = monasteryBehind(game, spot, second);
        game.placeTile(TileType.TowerField, TileRotation.UP, spot[0], spot[1]);
        game.state().placeTower(spot[0], spot[1], false);
        game.state().skip();
        assertEquals(StatePlacing.class, game.getState());
        assertNotNull(monastery.getMeeple());
        assertEquals(1, tileAt(game, spot[0], spot[1]).getTowerFloors());
        assertEquals(List.of(), round.getPlayer(0).getPrisoners());
        assertEquals(new TowerFloor(spot[0], spot[1], null), game.getRecord().decisions().getLast());
    }

    @Test
    @DisplayName("A meeple on a tower closes it: no more floors, but it can be captured like any meeple")
    void closeTowerTest() {
        TestGame game = newGame();
        Round round = game.getRound();
        Player first = round.getPlayer(0);
        Player second = round.getPlayer(1);
        int[] spot = fieldSpotNextToStart(game);
        game.placeTile(TileType.TowerField, TileRotation.UP, spot[0], spot[1]);
        game.state().placeTower(spot[0], spot[1], true);
        assertEquals(StateManning.class, game.getState(), "A tower without a floor cannot take a meeple");
        game.state().placeTower(spot[0], spot[1], false);
        assertEquals(StatePlacing.class, game.getState());

        int[] other = {spot[0] + spot[2], spot[1] + spot[3]};
        game.placeTile(TileType.Monastery, TileRotation.UP, other[0], other[1]); // second player
        game.state().placeTower(spot[0], spot[1], true);

        Tile tower = tileAt(game, spot[0], spot[1]);
        assertEquals(StatePlacing.class, game.getState());
        assertNotNull(tower.getTowerMeeple());
        assertEquals(second, tower.getTowerMeeple().getOwner());
        assertFalse(tower.isTowerOpen());
        assertEquals(GameSettings.MAXIMAL_MEEPLES - 1, second.getFreeMeeples());
        assertEquals(new TowerMeeple(spot[0], spot[1], MeepleKind.STANDARD), game.getRecord().decisions().getLast());

        assertEquals(first, round.getActivePlayer());
        game.placeTile(TileType.Monastery, TileRotation.UP, other[0] + spot[2], other[1] + spot[3]);
        game.state().placeTower(spot[0], spot[1], false);
        assertEquals(1, tower.getTowerFloors(), "A closed tower does not grow");
        assertEquals(StateManning.class, game.getState());
        assertEquals(List.of(new Tower.Capture(spot[0], spot[1], true)), Tower.captureTargets(game.getGrid(), tower));
    }

    @Test
    @DisplayName("The active player buys back a meeple once per turn, before the tile or after it")
    void ransomTurnTest() {
        TestGame game = newGame();
        Round round = game.getRound();
        Player first = round.getPlayer(0);
        Player second = round.getPlayer(1);
        for (int i = 0; i < 2; i++) {
            second.addPrisoner(new Prisoner(first, MeepleKind.STANDARD));
            first.giveUpToCaptivity(MeepleKind.STANDARD);
        }
        first.addPoints(10, TerrainType.FIELDS);
        assertEquals(StatePlacing.class, game.getState());

        game.state().buyBack(1, MeepleKind.STANDARD);
        assertEquals(7, first.getScore());
        assertEquals(1, second.getPrisoners().size());
        assertTrue(round.hasBoughtBack());
        game.state().buyBack(1, MeepleKind.STANDARD);
        assertEquals(7, first.getScore(), "Once per turn");

        int[] spot = fieldSpotNextToStart(game);
        game.placeTile(TileType.TowerField, TileRotation.UP, spot[0], spot[1]);
        game.state().buyBack(1, MeepleKind.STANDARD);
        assertEquals(7, first.getScore(), "Still the same turn");
        game.skipMeeplePlacement();

        game.placeTileWithoutMeeple(TileType.Monastery, TileRotation.UP, spot[0] + spot[2], spot[1] + spot[3]); // second player
        assertEquals(first, round.getActivePlayer());
        assertFalse(round.hasBoughtBack());
        int[] third = {spot[0] + 2 * spot[2], spot[1] + 2 * spot[3]};
        game.placeTile(TileType.Monastery, TileRotation.UP, third[0], third[1]);
        game.state().buyBack(1, MeepleKind.STANDARD); // after the tile
        assertEquals(4, first.getScore());
        assertEquals(List.of(), second.getPrisoners());
        game.skipMeeplePlacement();
        assertEquals(List.of(new BuyBack(1, MeepleKind.STANDARD)),
                game.getRecord().decisions().stream().filter(BuyBack.class::isInstance).skip(1).toList());
    }

    @Test
    @DisplayName("The foundation is drawn on its tile where the classic art prints it, and turns with the tile")
    void foundationTest() {
        for (TileType type : TileType.validTiles()) {
            if (!type.hasMark(TileMark.TOWER)) {
                assertEquals(new TowerFoundation.Share(0.5, 0.5), TowerFoundation.of(type, TileRotation.UP), type.name());
                continue;
            }
            TowerFoundation.Share up = TowerFoundation.of(type, TileRotation.UP);
            assertTrue(up.x() > 0.1 && up.x() < 0.9 && up.y() > 0.1 && up.y() < 0.9, type.name());
            TowerFoundation.Share right = TowerFoundation.of(type, TileRotation.TILTED_RIGHT);
            assertEquals(1 - up.y(), right.x(), 1e-9, type.name() + " a quarter turn clockwise");
            assertEquals(up.x(), right.y(), 1e-9, type.name());
            TowerFoundation.Share around = TowerFoundation.of(type, TileRotation.UPSIDE_DOWN);
            assertEquals(1 - up.x(), around.x(), 1e-9, type.name());
            assertEquals(1 - up.y(), around.y(), 1e-9, type.name());
        }
    }

    @Test
    @DisplayName("The record keeps floors with their capture, meeples on towers and ransoms")
    void recordTest() {
        List<GameRecord.Decision> decisions = List.of(new TowerFloor(3, 4, null), new TowerFloor(3, 4, new Tower.Capture(3, 6, true)),
                new TowerFloor(5, 5, new Tower.Capture(5, 6, false)), new TowerMeeple(2, 2, MeepleKind.LARGE), new BuyBack(1, MeepleKind.MAYOR));
        GameRecord record = GameRecord.start(new GameSettings(), 2, 5L).withDecisions(decisions);
        GameRecord parsed = GameRecord.parse(record.toText());
        assertEquals(record, parsed);
        String text = record.toText();
        assertTrue(text.contains("floor 3 4 "), text);
        assertTrue(text.contains("floor 3 4 3 6 tower\n"));
        assertTrue(text.contains("floor 5 5 5 6 feature\n"));
        assertTrue(text.contains("towermeeple 2 2 " + MeepleKind.LARGE + "\n"));
        assertTrue(text.contains("buyback 1 " + MeepleKind.MAYOR + "\n"));
    }

    @Test
    @DisplayName("Games of computer players with towers can be replayed, and no meeple is lost or invented")
    void replayTest() {
        int towerDecisions = 0;
        for (long seed = 1; seed <= 8; seed++) {
            GameSettings settings = new GameSettings();
            settings.setAIMoveDelay(0);
            settings.setGridWidth(13);
            settings.setGridHeight(13);
            settings.setTilesPerPlayer(1);
            settings.setTileStackSeed(seed);
            TileDistributionPreset.OFFICIAL_TOWER.applyTo(settings.getTileDistribution());
            settings.setPlayerComputerControlled(true, 0);
            settings.setPlayerComputerControlled(true, 1);
            StateExposingStateMachine machine = new StateExposingStateMachine(TestUserInterface.create(false),
                    new RuleBasedAI(settings, new Random(seed)), settings, false);
            machine.getCurrentState().newRound(2);
            GameRecord record = machine.getRecorder().getRecord().orElseThrow();
            assertFalse(record.scores().isEmpty(), "Seed " + seed + " did not end");
            towerDecisions += record.decisions().stream().filter(it -> it instanceof TowerFloor || it instanceof TowerMeeple || it instanceof BuyBack)
                    .count();
            Round round = machine.getRound();
            for (int seat = 0; seat < 2; seat++) {
                Player player = round.getPlayer(seat);
                int held = (int) round.getPlayer(1 - seat).getPrisoners().stream().filter(it -> it.owner() == player).count();
                assertEquals(GameSettings.MAXIMAL_MEEPLES, player.getFreeMeeples() + player.getPlacedMeeples().size() + held,
                        "Seed " + seed + ": the meeples of seat " + seat);
            }
            GameRecord replayed = GameReplay.play(record, TestUserInterface.create(false));
            assertEquals(record.toText(), replayed.toText(), "Seed " + seed);
        }
        assertTrue(towerDecisions > 0, "The computer should use towers");
    }
}
