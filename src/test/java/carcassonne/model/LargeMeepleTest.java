package carcassonne.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import carcassonne.control.replay.GameRecord;
import carcassonne.control.state.StatePlacing;
import carcassonne.model.grid.CastleAndRoadPattern;
import carcassonne.model.grid.Grid;
import carcassonne.model.grid.GridDirection;
import carcassonne.model.terrain.TerrainType;
import carcassonne.model.tile.Expansion;
import carcassonne.model.tile.Tile;
import carcassonne.model.tile.TileRotation;
import carcassonne.model.tile.TileType;
import carcassonne.settings.GameSettings;
import carcassonne.testutils.TestGame;

/**
 * The large meeple of Inns and Cathedrals counts as two meeples for the majority of a feature.
 */
class LargeMeepleTest {

    @Test
    @DisplayName("Only games with the expansion give every player a large meeple")
    void supplyTest() {
        GameSettings settings = new GameSettings();
        assertFalse(new Player(0, settings).hasLargeMeeple());
        Expansion.INNS_AND_CATHEDRALS.addTo(settings.getTileDistribution());
        Player player = new Player(0, settings);
        assertTrue(player.hasLargeMeeple());
        Meeple large = player.getLargeMeeple();
        assertTrue(large.isLarge());
        assertEquals(2, large.getStrength());
        assertFalse(player.hasLargeMeeple());
        assertEquals(GameSettings.MAXIMAL_MEEPLES, player.getFreeMeeples(), "The large meeple is not one of the standard meeples.");
    }

    @Test
    @DisplayName("A large meeple wins against a single standard meeple and ties with two")
    void majorityTest() {
        GameSettings settings = new GameSettings();
        Expansion.INNS_AND_CATHEDRALS.addTo(settings.getTileDistribution());
        Player first = new Player(0, settings);
        Player second = new Player(1, settings);
        Grid grid = new Grid(3, 3, true);
        FreeTile edge = place(grid, TileType.CastleEdge, TileRotation.TILTED_RIGHT, 1, 0);
        FreeTile wall = place(grid, TileType.CastleWall, TileRotation.TILTED_LEFT, 2, 0);
        grid.getFoundation().getTile().placeMeeple(first, GridDirection.NORTH, true, settings);
        edge.force(second.getMeeple(), GridDirection.EAST); // the rules only allow one meeple per castle, the test needs two

        CastleAndRoadPattern castle = new CastleAndRoadPattern(grid.getFoundation(), GridDirection.NORTH, TerrainType.CASTLE);
        assertEquals(List.of(first), castle.getDominantPlayers());

        wall.force(second.getMeeple(), GridDirection.WEST);
        CastleAndRoadPattern shared = new CastleAndRoadPattern(grid.getFoundation(), GridDirection.NORTH, TerrainType.CASTLE);
        assertEquals(2, shared.getDominantPlayers().size());

        grid.getFoundation().getTile().removeMeeple();
        assertTrue(first.hasLargeMeeple(), "The large meeple returns to its owner.");
        assertEquals(GameSettings.MAXIMAL_MEEPLES, first.getFreeMeeples(), "The standard supply did not change.");
    }

    @Test
    @DisplayName("A large meeple placed in a game takes no standard meeple and is recorded")
    void gameTest() {
        TestGame game = new TestGame(false);
        Expansion.INNS_AND_CATHEDRALS.addTo(game.getSettings().getTileDistribution());
        game.newRound(2, 3, 3);
        Player player = game.getRound().getActivePlayer();
        assertTrue(player.hasLargeMeeple());

        game.placeTile(TileType.Road, TileRotation.TILTED_RIGHT, 2, 1);
        game.state().placeMeeple(GridDirection.CENTER, true);

        assertEquals(StatePlacing.class, game.state().getClass());
        assertFalse(player.hasLargeMeeple());
        assertEquals(GameSettings.MAXIMAL_MEEPLES, player.getFreeMeeples());
        assertTrue(game.getGrid().getSpot(2, 1).getTile().getMeeple().isLarge());
    }

    @Test
    @DisplayName("The record keeps the large meeple")
    void recordTest() {
        GameSettings settings = new GameSettings();
        GameRecord.Move move = new GameRecord.Move(TileType.Monastery, TileRotation.UP, 1, 2, GridDirection.CENTER, true);
        GameRecord record = GameRecord.start(settings, 2, 5L).withDecisions(List.of(move));
        GameRecord read = GameRecord.parse(record.toText());
        assertEquals(record, read);
        assertTrue(((GameRecord.Move) read.decisions().getFirst()).large());
    }

    private FreeTile place(Grid grid, TileType type, TileRotation rotation, int x, int y) {
        FreeTile tile = new FreeTile(type);
        tile.rotateTo(rotation);
        assertTrue(grid.place(x, y, tile));
        return tile;
    }

    // a tile that takes a meeple without checking the placement rules
    private static class FreeTile extends Tile {
        FreeTile(TileType type) {
            super(type);
        }

        void force(Meeple forced, GridDirection position) {
            meeple = forced;
            forced.setLocation(getGridSpot());
            forced.setPosition(position);
        }
    }
}
