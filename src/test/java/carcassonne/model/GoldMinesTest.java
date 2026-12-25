package carcassonne.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import carcassonne.control.replay.GameRecord;
import carcassonne.control.replay.GameRecord.Gold;
import carcassonne.control.replay.GameReplay;
import carcassonne.control.state.StateExposingStateMachine;
import carcassonne.control.state.StateGold;
import carcassonne.control.state.StateManning;
import carcassonne.model.ai.RuleBasedAI;
import carcassonne.model.grid.GridDirection;
import carcassonne.model.tile.Expansion;
import carcassonne.model.tile.Tile;
import carcassonne.model.tile.TileDistributionPreset;
import carcassonne.model.tile.TileMark;
import carcassonne.model.tile.TileRotation;
import carcassonne.model.tile.TileType;
import carcassonne.settings.GameSettings;
import carcassonne.testutils.TestGame;
import carcassonne.testutils.TestUserInterface;

/**
 * The gold ingots of The Gold Mines.
 */
class GoldMinesTest {

    private static TestGame newGame() {
        TestGame game = new TestGame(false);
        Expansion.GOLD_MINES.addTo(game.getSettings().getTileDistribution());
        game.getSettings().setPlayerComputerControlled(false, 0);
        game.getSettings().setPlayerComputerControlled(false, 1);
        game.newRound(2, 7, 7);
        return game;
    }

    private static Tile tileAt(TestGame game, int x, int y) {
        return game.getGrid().getSpot(x, y).getTile();
    }

    @Test
    @DisplayName("The expansion is on when its eight tiles are in the distribution, and only they show a gold symbol")
    void expansionTest() {
        GameSettings settings = new GameSettings();
        assertFalse(settings.isGoldMinesEnabled());
        Expansion.GOLD_MINES.addTo(settings.getTileDistribution());
        assertTrue(settings.isGoldMinesEnabled());
        assertEquals(8, Expansion.GOLD_MINES.getTiles().values().stream().mapToInt(Integer::intValue).sum());
        for (TileType type : TileType.validTiles()) {
            assertEquals(Expansion.GOLD_MINES.getTiles().containsKey(type), type.hasMark(TileMark.GOLD), type.name());
        }
        TileDistributionPreset.OFFICIAL_GOLD_MINES.applyTo(settings.getTileDistribution());
        assertTrue(settings.isGoldMinesEnabled());
        TileDistributionPreset.OFFICIAL.applyTo(settings.getTileDistribution());
        assertFalse(settings.isGoldMinesEnabled(), "The base game preset leaves the expansion out");
    }

    @Test
    @DisplayName("Each ingot is worth 1 point up to 3 ingots, 2 up to 6, 3 up to 9 and 4 from 10 on")
    void chartTest() {
        int[] expected = {0, 1, 1, 1, 2, 2, 2, 3, 3, 3, 4, 4, 4, 4, 4, 4, 4};
        for (int ingots = 1; ingots <= Round.GOLD_SUPPLY; ingots++) {
            assertEquals(expected[ingots], Round.pointsPerGoldIngot(ingots), ingots + " ingots");
        }
    }

    @Test
    @DisplayName("A gold tile gets an ingot, and the player puts the second one on a tile next to it by clicking the tile")
    void placementTest() {
        TestGame game = newGame();
        Round round = game.getRound();
        game.placeTile(TileType.GoldMonasteryRoads, TileRotation.UP, 2, 3);
        assertEquals(StateGold.class, game.getState(), "The player chooses the tile for the second ingot");
        assertEquals(1, tileAt(game, 2, 3).getGoldIngots(), "The first ingot lies on the gold tile");
        game.state().placeTile(5, 5); // not a tile next to the gold tile
        assertEquals(StateGold.class, game.getState());
        game.state().skip();
        assertEquals(StateGold.class, game.getState(), "The choice cannot be skipped");

        game.state().placeTile(3, 3);
        assertEquals(StateManning.class, game.getState());
        assertEquals(1, tileAt(game, 3, 3).getGoldIngots());
        assertEquals(Round.GOLD_SUPPLY - 2, round.goldLeft());
        game.skipMeeplePlacement();
    }

    @Test
    @DisplayName("A tile without a gold symbol does not ask for an ingot")
    void plainTileTest() {
        TestGame game = newGame();
        game.placeTile(TileType.Road, TileRotation.TILTED_RIGHT, 4, 3);
        assertEquals(StateManning.class, game.getState());
        assertEquals(Round.GOLD_SUPPLY, game.getRound().goldLeft());
        assertEquals(0, tileAt(game, 4, 3).getGoldIngots());
    }

    @Test
    @DisplayName("Ingots stay on their tile as long as the feature is open, and the player with the majority takes them when it is completed")
    void completionTest() {
        TestGame game = newGame();
        Player first = game.getRound().getPlayer(0);
        Player second = game.getRound().getPlayer(1);
        // the road of the foundation (3, 3) ends at a monastery road tile on the east side, where the first player has a meeple
        game.placeTileAndMeeple(TileType.MonasteryRoad, TileRotation.TILTED_RIGHT, 4, 3, GridDirection.WEST);
        // the second player continues it on the west side with a gold tile, whose road bends to the north
        game.placeTile(TileType.GoldMonasteryRoads, TileRotation.UP, 2, 3);
        game.state().placeTile(3, 3);
        assertEquals(0, first.getGold());
        assertEquals(1, tileAt(game, 2, 3).getGoldIngots());
        assertEquals(1, tileAt(game, 3, 3).getGoldIngots());
        game.skipMeeplePlacement();
        game.placeTileWithoutMeeple(TileType.CastleWall, TileRotation.UPSIDE_DOWN, 3, 2); // the first player
        assertEquals(0, first.getGold(), "The road is still open");
        game.placeTileWithoutMeeple(TileType.MonasteryRoad, TileRotation.UP, 2, 2); // the second player ends the road

        assertEquals(2, first.getGold(), "The two ingots on the road go to its owner, whoever completes it");
        assertEquals(0, second.getGold());
        assertEquals(4, first.getScore(), "The road of four tiles scores as usual");
        assertEquals(0, tileAt(game, 2, 3).getGoldIngots());
        assertEquals(0, tileAt(game, 3, 3).getGoldIngots());
        assertEquals(Round.GOLD_SUPPLY - 2, game.getRound().goldLeft(), "The ingots of the players are not in the supply");
    }

    @Test
    @DisplayName("A completed feature without an owner leaves its ingots on the tiles")
    void unownedFeatureTest() {
        TestGame game = newGame();
        game.placeTileWithoutMeeple(TileType.MonasteryRoad, TileRotation.TILTED_RIGHT, 4, 3);
        game.placeTile(TileType.GoldMonasteryRoads, TileRotation.UP, 2, 3);
        game.state().placeTile(3, 3);
        game.skipMeeplePlacement();
        game.placeTileWithoutMeeple(TileType.CastleWall, TileRotation.UPSIDE_DOWN, 3, 2);
        game.placeTileWithoutMeeple(TileType.MonasteryRoad, TileRotation.UP, 2, 2); // completes the road that nobody lives on

        assertEquals(1, tileAt(game, 2, 3).getGoldIngots());
        assertEquals(1, tileAt(game, 3, 3).getGoldIngots());
        assertEquals(0, game.getRound().getPlayer(0).getGold());
        assertEquals(0, game.getRound().getPlayer(1).getGold());
        assertEquals(Round.GOLD_SUPPLY - 2, game.getRound().goldLeft());
    }

    @Test
    @DisplayName("The ingots of a monastery are the ones on its tile and on the eight tiles around it")
    void monasteryTilesTest() {
        TestGame game = newGame();
        game.placeTile(TileType.GoldMonasteryRoads, TileRotation.UP, 2, 3);
        game.state().placeTile(3, 3);
        game.skipMeeplePlacement();
        game.placeTile(TileType.GoldMonasteryRoads, TileRotation.UP, 1, 3);
        game.state().placeTile(2, 3);
        List<Tile> tiles = game.getGrid().getSpot(1, 3).createPattern(GridDirection.CENTER).getTiles();
        assertEquals(2, tiles.size(), "The monastery and the tile next to it, the foundation is two tiles away");
        assertTrue(tiles.contains(tileAt(game, 1, 3)));
        assertTrue(tiles.contains(tileAt(game, 2, 3)));
        assertEquals(2, tileAt(game, 2, 3).getGoldIngots());
    }

    @Test
    @DisplayName("Once the sixteen ingots are used, a gold tile gets no more")
    void emptySupplyTest() {
        TestGame game = newGame();
        Round round = game.getRound();
        Tile spare = new Tile(TileType.Road);
        for (int i = 0; i < Round.GOLD_SUPPLY - 1; i++) {
            assertTrue(round.placeGold(spare));
        }
        assertEquals(1, round.goldLeft());
        game.placeTile(TileType.GoldMonasteryRoads, TileRotation.UP, 2, 3);
        assertEquals(StateManning.class, game.getState(), "No second ingot is left to place");
        assertEquals(1, tileAt(game, 2, 3).getGoldIngots());
        assertEquals(0, tileAt(game, 3, 3).getGoldIngots());
        assertEquals(0, round.goldLeft());
        assertFalse(round.placeGold(spare));
        assertEquals(Round.GOLD_SUPPLY - 1, spare.getGoldIngots());
    }

    @Test
    @DisplayName("The ingots of a feature go one by one to its owners, clockwise from the active player")
    void sharedAwardTest() {
        TestGame game = newGame();
        Round round = game.getRound();
        Player first = round.getPlayer(0);
        Player second = round.getPlayer(1);
        game.placeTileWithoutMeeple(TileType.Road, TileRotation.TILTED_RIGHT, 4, 3); // the second player is active now
        assertEquals(second, round.getActivePlayer());
        Tile tile = new Tile(TileType.Road);
        for (int i = 0; i < 3; i++) {
            round.placeGold(tile);
        }
        List<Tile> changed = round.awardGold(List.of(tile), List.of(first, second));
        assertEquals(List.of(tile), changed);
        assertEquals(2, second.getGold(), "The active player gets the first and the third ingot");
        assertEquals(1, first.getGold());
        assertEquals(0, tile.getGoldIngots());
        assertEquals(Round.GOLD_SUPPLY - 3, round.goldLeft());
        assertEquals(List.of(), round.awardGold(List.of(tile), List.of(first)), "A tile without ingots does not change");
        assertEquals(List.of(), round.awardGold(List.of(tile), List.of()));
    }

    @Test
    @DisplayName("At the end every ingot scores as the chart says for the ingots of its player, and the ingots on tiles are lost")
    void endScoringTest() {
        TestGame game = newGame();
        Round round = game.getRound();
        Player first = round.getPlayer(0);
        Player second = round.getPlayer(1);
        first.addGold(5);
        second.addGold(1);
        round.placeGold(new Tile(TileType.Road));
        round.scoreGold();
        assertEquals(10, first.getScore(), "Five ingots at 2 points");
        assertEquals(1, second.getScore());
    }

    @Test
    @DisplayName("The record keeps the tile of the second ingot")
    void recordTest() {
        Gold gold = new Gold(4, 5);
        GameRecord record = GameRecord.start(new GameSettings(), 2, 5L).withDecisions(List.of(gold));
        assertEquals(record, GameRecord.parse(record.toText()));
        assertTrue(record.toText().contains("gold 4 5\n"));
    }

    @Test
    @DisplayName("Games of computer players with gold can be replayed, and no ingot is lost or invented")
    void replayTest() {
        int choices = 0;
        int collected = 0;
        for (long seed = 1; seed <= 6; seed++) {
            GameSettings settings = new GameSettings();
            settings.setAIMoveDelay(0);
            settings.setGridWidth(11);
            settings.setGridHeight(11);
            settings.setTilesPerPlayer(1);
            settings.setTileStackSeed(seed);
            TileDistributionPreset.OFFICIAL_GOLD_MINES.applyTo(settings.getTileDistribution());
            settings.setPlayerComputerControlled(true, 0);
            settings.setPlayerComputerControlled(true, 1);
            StateExposingStateMachine machine = new StateExposingStateMachine(TestUserInterface.create(false),
                    new RuleBasedAI(settings, new Random(seed)), settings, false);
            machine.getCurrentState().newRound(2);
            GameRecord record = machine.getRecorder().getRecord().orElseThrow();
            assertFalse(record.scores().isEmpty(), "Seed " + seed + " did not end");
            choices += record.decisions().stream().filter(Gold.class::isInstance).count();
            Round round = machine.getRound();
            collected += round.getPlayer(0).getGold() + round.getPlayer(1).getGold();
            assertTrue(round.goldLeft() >= 0);
            GameRecord replayed = GameReplay.play(record, TestUserInterface.create(false));
            assertEquals(record.toText(), replayed.toText(), "Seed " + seed);
        }
        assertTrue(choices > 0, "The AI should choose the tile of a second ingot");
        assertTrue(collected > 0, "Some features with ingots are completed");
    }
}
