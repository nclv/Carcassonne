package carcassonne.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import carcassonne.control.replay.GameRecord;
import carcassonne.control.replay.GameRecord.Wagon;
import carcassonne.control.replay.GameReplay;
import carcassonne.control.state.StateExposingStateMachine;
import carcassonne.control.state.StateManning;
import carcassonne.control.state.StatePlacing;
import carcassonne.control.state.StateWagon;
import carcassonne.model.ai.RuleBasedAI;
import carcassonne.model.grid.Grid;
import carcassonne.model.grid.GridDirection;
import carcassonne.model.grid.WagonTarget;
import carcassonne.model.terrain.TerrainType;
import carcassonne.model.tile.Expansion;
import carcassonne.model.tile.Tile;
import carcassonne.model.tile.TileRotation;
import carcassonne.model.tile.TileType;
import carcassonne.settings.GameSettings;
import carcassonne.testutils.TestGame;
import carcassonne.testutils.TestUserInterface;

/**
 * The wagon of the Abbey and Mayor expansion, which moves on to a free feature nearby after it scored.
 */
class WagonTest {

    private static TestGame gameWithWagonOnRoad() {
        TestGame game = new TestGame(false);
        Expansion.ABBEY_AND_MAYOR.addTo(game.getSettings().getTileDistribution());
        game.getSettings().setPlayerComputerControlled(false, 0);
        game.getSettings().setPlayerComputerControlled(false, 1);
        game.newRound(2, 7, 7);
        // the foundation (3, 3) has a castle in the north and a road from west to east
        game.placeTile(TileType.RoadEnd, rotationWith(TileType.RoadEnd, GridDirection.EAST, TerrainType.ROAD), 2, 3);
        game.state().placeMeeple(GridDirection.EAST, MeepleKind.WAGON);
        // the second player closes the road, so the wagon of the first player scores
        game.placeTileWithoutMeeple(TileType.RoadEnd, rotationWith(TileType.RoadEnd, GridDirection.WEST, TerrainType.ROAD), 4, 3);
        return game;
    }

    private static TileRotation rotationWith(TileType type, GridDirection side, TerrainType terrain) {
        for (TileRotation rotation : TileRotation.values()) {
            Tile tile = new Tile(type);
            tile.rotateTo(rotation);
            if (tile.getTerrain(side) == terrain) {
                return rotation;
            }
        }
        throw new IllegalArgumentException("No rotation of " + type + " has " + terrain + " at " + side);
    }

    @Test
    @DisplayName("Only games with the expansion give every player a wagon")
    void supplyTest() {
        assertFalse(new Player(0, new GameSettings()).hasSpecialMeeple(MeepleKind.WAGON));
        GameSettings settings = new GameSettings();
        Expansion.ABBEY_AND_MAYOR.addTo(settings.getTileDistribution());
        Player player = new Player(0, settings);
        assertTrue(player.hasSpecialMeeple(MeepleKind.WAGON));
        player.restrictMeeplesTo(MeepleKind.WAGON);
        assertTrue(player.hasMeeple(MeepleKind.WAGON));
        assertFalse(player.hasMeeple(MeepleKind.STANDARD));
        assertFalse(player.hasMeeple(MeepleKind.MAYOR));
        player.restrictMeeplesTo(null);
        assertTrue(player.hasMeeple(MeepleKind.STANDARD));
    }

    @Test
    @DisplayName("Without standard meeples a plain placement fails, but a special meeple still goes")
    void noStandardMeepleTest() {
        TestGame game = new TestGame(false);
        Expansion.ABBEY_AND_MAYOR.addTo(game.getSettings().getTileDistribution());
        game.getSettings().setPlayerComputerControlled(false, 0);
        game.getSettings().setPlayerComputerControlled(false, 1);
        game.newRound(2, 7, 7);
        Player first = game.getRound().getPlayer(0);
        for (int i = 0; i < GameSettings.MAXIMAL_MEEPLES; i++) {
            first.getMeeple();
        }
        game.placeTile(TileType.RoadEnd, rotationWith(TileType.RoadEnd, GridDirection.EAST, TerrainType.ROAD), 2, 3);
        game.state().placeMeeple(GridDirection.EAST, MeepleKind.STANDARD);
        assertEquals(StateManning.class, game.getState(), "There is no standard meeple left");
        game.state().placeMeeple(GridDirection.EAST, MeepleKind.WAGON);
        assertEquals(StatePlacing.class, game.getState());
    }

    @Test
    @DisplayName("A scored wagon is offered the free features next to it, and the owner moves it")
    void moveTest() {
        TestGame game = gameWithWagonOnRoad();
        Player first = game.getRound().getPlayer(0);
        assertEquals(3, first.getScore(), "The road of three tiles scores");
        assertTrue(first.hasSpecialMeeple(MeepleKind.WAGON), "The scored wagon is back");
        assertEquals(StateWagon.class, game.getState());
        assertEquals(first.getNumber(), game.state().getActivePlayerNumber().orElseThrow());

        Grid grid = game.getGrid();
        List<WagonTarget> targets = grid.getWagonTargets(grid.getSpot(2, 3), game.getSettings());
        assertEquals(List.of(new WagonTarget(3, 3, GridDirection.NORTH)), targets, "Only the castle is free and unfinished");

        game.state().placeTile(3, 3);
        game.state().placeMeeple(GridDirection.NORTH, MeepleKind.STANDARD);

        assertEquals(StatePlacing.class, game.getState());
        Tile foundation = grid.getSpot(3, 3).getTile();
        assertTrue(foundation.hasMeeple());
        assertEquals(MeepleKind.WAGON, foundation.getMeeple().getKind());
        assertEquals(first, foundation.getMeeple().getOwner());
        assertFalse(first.hasSpecialMeeple(MeepleKind.WAGON));
        assertEquals(first, game.getRound().getActivePlayer(), "The turn goes on after the wagon moved");
        assertTrue(first.hasMeeple(MeepleKind.STANDARD), "The restriction to the wagon ended");
    }

    @Test
    @DisplayName("A wagon can only move to a target, and the owner may leave it")
    void rejectAndSkipTest() {
        TestGame game = gameWithWagonOnRoad();
        Player first = game.getRound().getPlayer(0);
        game.state().placeTile(1, 1); // not a target, the first tile stays selected
        game.state().placeMeeple(GridDirection.EAST, MeepleKind.WAGON); // the road is complete
        assertEquals(StateWagon.class, game.getState());
        assertFalse(game.getGrid().getSpot(3, 3).getTile().hasMeeple());

        game.state().skip();
        assertEquals(StatePlacing.class, game.getState());
        assertFalse(game.getGrid().getSpot(3, 3).getTile().hasMeeple());
        assertTrue(first.hasSpecialMeeple(MeepleKind.WAGON));
        GameRecord record = game.getRecord();
        assertEquals(new Wagon(null), record.decisions().getLast());
    }

    @Test
    @DisplayName("A tile with a meeple and a feature that is occupied are no targets")
    void blockedTargetTest() {
        TestGame game = new TestGame(false);
        Expansion.ABBEY_AND_MAYOR.addTo(game.getSettings().getTileDistribution());
        game.getSettings().setPlayerComputerControlled(false, 0);
        game.getSettings().setPlayerComputerControlled(false, 1);
        game.newRound(2, 7, 7);
        Grid grid = game.getGrid();
        List<WagonTarget> before = grid.getWagonTargets(grid.getFoundation(), game.getSettings());
        assertEquals(2, before.size(), "The castle and the road of the foundation");
        assertTrue(before.stream().anyMatch(it -> it.position() == GridDirection.NORTH));
        game.placeTile(TileType.CastleWall, rotationWith(TileType.CastleWall, GridDirection.SOUTH, TerrainType.CASTLE), 3, 2);
        game.state().placeMeeple(GridDirection.SOUTH, MeepleKind.STANDARD); // the castle of both tiles is occupied now
        List<WagonTarget> targets = grid.getWagonTargets(grid.getFoundation(), game.getSettings());
        assertEquals(1, targets.size(), "Only the road is free, the tile above has a meeple");
        assertEquals(TerrainType.ROAD, grid.getFoundation().getTile().getTerrain(targets.getFirst().position()));
    }

    @Test
    @DisplayName("The record has the choice of the wagon and plays it again")
    void recordTest() {
        GameRecord record = GameRecord.start(new GameSettings(), 2, 5L)
                .withDecisions(List.of(new Wagon(new WagonTarget(3, 4, GridDirection.WEST)), new Wagon(null)));
        assertEquals(record, GameRecord.parse(record.toText()));
        assertTrue(record.toText().contains("wagon 3 4 WEST\nwagon -\n"));
    }

    @Test
    @DisplayName("Games of computer players with wagons can be replayed")
    void replayTest() {
        int wagons = 0;
        for (long seed = 1; seed <= 6; seed++) {
            GameSettings settings = new GameSettings();
            settings.setAIMoveDelay(0);
            settings.setGridWidth(11);
            settings.setGridHeight(11);
            settings.setTilesPerPlayer(1);
            settings.setTileStackSeed(seed);
            Expansion.ABBEY_AND_MAYOR.addTo(settings.getTileDistribution());
            settings.setPlayerComputerControlled(true, 0);
            settings.setPlayerComputerControlled(true, 1);
            StateExposingStateMachine machine = new StateExposingStateMachine(TestUserInterface.create(false),
                    new RuleBasedAI(settings, new Random(seed)), settings, false);
            machine.getCurrentState().newRound(2);
            GameRecord record = machine.getRecorder().getRecord().orElseThrow();
            assertFalse(record.scores().isEmpty());
            wagons += record.decisions().stream().filter(Wagon.class::isInstance).count();
            GameRecord replayed = GameReplay.play(record, TestUserInterface.create(false));
            assertEquals(record.toText(), replayed.toText(), "Seed " + seed);
        }
        assertTrue(wagons > 0, "The AI should move a wagon in some of the games");
    }
}
