package carcassonne.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import carcassonne.control.state.StatePlacing;
import carcassonne.model.grid.FieldsPattern;
import carcassonne.model.grid.Grid;
import carcassonne.model.grid.GridDirection;
import carcassonne.model.tile.Expansion;
import carcassonne.model.tile.Tile;
import carcassonne.model.tile.TileRotation;
import carcassonne.model.tile.TileType;
import carcassonne.settings.GameSettings;
import carcassonne.testutils.TestGame;

/**
 * The barn of the Abbey and Mayor expansion.
 */
class BarnTest {

    private static GameSettings settingsWithExpansion() {
        GameSettings settings = new GameSettings();
        Expansion.ABBEY_AND_MAYOR.addTo(settings.getTileDistribution());
        return settings;
    }

    // The foundation of a 5x5 grid is on (2, 2). Below it is a finished castle of two tiles, and the junction of the
    // foundation, the road
    // tile on its east, the castle tile below and the monastery tile on the south east is a field junction.
    private Grid buildJunction() {
        Grid grid = new Grid(5, 5, true);
        place(grid, TileType.Road, TileRotation.TILTED_RIGHT, 3, 2);
        place(grid, TileType.CastleWall, TileRotation.UPSIDE_DOWN, 2, 3);
        place(grid, TileType.CastleWall, TileRotation.UP, 2, 4);
        place(grid, TileType.Monastery, TileRotation.UP, 3, 3);
        return grid;
    }

    @Test
    @DisplayName("The barn only fits on a corner where four tiles meet in a field")
    void junctionTest() {
        GameSettings settings = settingsWithExpansion();
        Player player = new Player(0, settings);
        Grid grid = buildJunction();
        Tile foundation = grid.getFoundation().getTile();
        assertTrue(grid.isFieldJunction(grid.getFoundation(), GridDirection.SOUTH_EAST));
        assertTrue(foundation.allowsPlacingMeeple(GridDirection.SOUTH_EAST, player, MeepleKind.BARN, settings));
        assertFalse(grid.isFieldJunction(grid.getFoundation(), GridDirection.NORTH_EAST), "The north east tile is missing");
        assertFalse(foundation.allowsPlacingMeeple(GridDirection.NORTH_EAST, player, MeepleKind.BARN, settings));
        assertFalse(foundation.allowsPlacingMeeple(GridDirection.SOUTH, player, MeepleKind.BARN, settings), "It is not a corner");
        assertFalse(foundation.allowsPlacingMeeple(GridDirection.NORTH, player, MeepleKind.BARN, settings), "It is not a field");
    }

    @Test
    @DisplayName("A barn scores 4 points per completed castle at the end of the game and farmers do not")
    void barnScoreTest() {
        GameSettings settings = settingsWithExpansion();
        Player barnOwner = new Player(0, settings);
        Player farmer = new Player(1, settings);
        Grid grid = buildJunction();
        Tile foundation = grid.getFoundation().getTile();
        grid.getSpot(3, 3).getTile().placeMeeple(farmer, GridDirection.SOUTH, MeepleKind.STANDARD, settings);
        FieldsPattern before = (FieldsPattern) grid.getFoundation().createPattern(GridDirection.SOUTH_EAST);
        assertEquals(1, before.getCastleCount());
        assertEquals(3, before.getPatternScore());
        assertEquals(List.of(farmer), before.getDominantPlayers());

        foundation.placeMeeple(barnOwner, GridDirection.SOUTH_EAST, MeepleKind.BARN, settings);
        FieldsPattern after = (FieldsPattern) grid.getFoundation().createPattern(GridDirection.SOUTH_EAST);
        assertTrue(after.hasBarn());
        assertEquals(4, after.getPatternScore());
        assertEquals(List.of(barnOwner), after.getDominantPlayers());
        assertEquals(List.of(farmer), after.getFarmerMajority());
        assertEquals(1, after.getFarmers().size());
        after.forceDisburse(false);
        assertEquals(4, barnOwner.getScore());
        assertEquals(0, farmer.getScore());
        assertFalse(barnOwner.hasSpecialMeeple(MeepleKind.BARN));
    }

    @Test
    @DisplayName("Placing a barn scores the farmers of the field with 3 points per castle and sends them home")
    void gameTest() {
        TestGame game = new TestGame(false);
        Expansion.ABBEY_AND_MAYOR.addTo(game.getSettings().getTileDistribution());
        game.getSettings().setPlayerComputerControlled(false, 0);
        game.getSettings().setPlayerComputerControlled(false, 1);
        game.newRound(2, 5, 5);
        Player first = game.getRound().getPlayer(0);
        Player second = game.getRound().getPlayer(1);

        game.placeTileWithoutMeeple(TileType.Road, TileRotation.TILTED_RIGHT, 3, 2);
        game.placeTileAndMeeple(TileType.CastleWall, TileRotation.UPSIDE_DOWN, 2, 3, GridDirection.NORTH); // a farmer of the second player
        game.placeTileWithoutMeeple(TileType.CastleWall, TileRotation.UP, 2, 4);
        assertEquals(GameSettings.MAXIMAL_MEEPLES - 1, second.getFreeMeeples());

        game.placeTile(TileType.Monastery, 3, 3);
        game.state().placeMeeple(GridDirection.NORTH_WEST, MeepleKind.BARN);

        assertEquals(StatePlacing.class, game.state().getClass());
        assertEquals(3, second.getScore(), "One finished castle next to the field");
        assertEquals(0, first.getScore());
        assertEquals(GameSettings.MAXIMAL_MEEPLES, second.getFreeMeeples(), "The farmer went home");
        assertFalse(second.hasSpecialMeeple(MeepleKind.BARN));
        assertNull(game.getGrid().getSpot(2, 3).getTile().getMeeple());
        assertEquals(MeepleKind.BARN, game.getGrid().getSpot(3, 3).getTile().getMeeple().getKind());
    }

    private void place(Grid grid, TileType type, TileRotation rotation, int x, int y) {
        Tile tile = new Tile(type);
        tile.rotateTo(rotation);
        assertTrue(grid.place(x, y, tile), type + " at " + x + ", " + y);
    }
}
