package carcassonne;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import carcassonne.control.replay.GameRecord;
import carcassonne.control.state.StatePlacing;
import carcassonne.model.Player;
import carcassonne.model.grid.Grid;
import carcassonne.model.tile.Tile;
import carcassonne.model.tile.TileRotation;
import carcassonne.model.tile.TileType;
import carcassonne.settings.RuleOption;
import carcassonne.testutils.TestGame;

/**
 * A tile that fits nowhere is discarded and the player draws another one, a tile that fits cannot be skipped.
 */
class TileDiscardTest {
    private TestGame game;

    @BeforeEach
    void setUp() {
        game = new TestGame(false);
    }

    @Test
    @DisplayName("A tile that fits nowhere is discarded and the same player draws again")
    void discardTest() {
        game.newRound(2, 3, 1); // the first tile has roads on its east and west side, a castle tile fits nowhere next to it
        Player player = game.getRound().getActivePlayer();
        Tile stuck = give(player, TileType.CastleCenter);
        int stackBefore = game.getTileStack().getSize();
        game.skipTilePlacement();
        assertEquals(StatePlacing.class, game.getState());
        assertSame(player, game.getRound().getActivePlayer());
        assertEquals(stackBefore - 1, game.getTileStack().getSize(), "Another tile was drawn");
        assertEquals(1, player.getHandOfTiles().size());
        assertFalse(player.getHandOfTiles().contains(stuck));
        assertNotSame(stuck, player.getHandOfTiles().iterator().next());
        assertEquals(1, placedTiles(), "The computer player did not play");
    }

    @Test
    @DisplayName("A tile that fits somewhere has to be placed")
    void refusalTest() {
        game.newRound(2, 3, 3);
        Player player = game.getRound().getActivePlayer();
        Tile tile = player.getHandOfTiles().iterator().next();
        int stackBefore = game.getTileStack().getSize();
        game.skipTilePlacement();
        assertSame(player, game.getRound().getActivePlayer());
        assertTrue(player.getHandOfTiles().contains(tile));
        assertEquals(stackBefore, game.getTileStack().getSize());
        assertEquals(1, placedTiles(), "The computer player did not play");
    }

    @Test
    @DisplayName("With more tiles on the hand a skipped tile goes under the stack and the turn passes")
    void handTest() {
        game.getSettings().setTilesPerPlayer(2);
        game.newRound(2, 3, 3);
        game.skipTilePlacement();
        assertEquals(2, placedTiles(), "The turn passed and the computer player placed a tile");
    }

    @Test
    @DisplayName("Old replays keep the old rule")
    void legacyTest() {
        game.getSettings().setEnabled(RuleOption.LEGACY_TILE_DROPPING, true);
        game.newRound(2, 3, 3);
        game.skipTilePlacement();
        assertEquals(2, placedTiles(), "The turn passed and the computer player placed a tile");
        String text = GameRecord.FILE_HEADER;
        assertTrue(GameRecord.parse(text + "\nplayers 2\ngrid 3 3\nhand 1\nstack 1 1\nrules enclaves=true fortifying=false split=false\n"
                + "meeples ROAD=true CASTLE=true MONASTERY=true FIELDS=true\n").options().isEmpty());
        assertTrue(GameRecord.parse("carcassonne-replay 1\nplayers 2\ngrid 3 3\nhand 1\nstack 1 1\nrules enclaves=true fortifying=false split=false\n"
                + "meeples ROAD=true CASTLE=true MONASTERY=true FIELDS=true\n").options().contains(RuleOption.LEGACY_TILE_DROPPING));
    }

    @Test
    @DisplayName("A tile fits when a free spot and a rotation match its neighbors")
    void canPlaceTest() {
        Grid grid = new Grid(3, 1, true);
        assertFalse(grid.canPlace(new Tile(TileType.CastleCenter)));
        assertTrue(grid.canPlace(new Tile(TileType.RoadCurve)));
        Tile turned = new Tile(TileType.RoadCurve);
        turned.rotateTo(TileRotation.TILTED_RIGHT);
        assertTrue(grid.canPlace(turned));
        assertEquals(TileRotation.TILTED_RIGHT, turned.getRotation(), "The tile is not turned");
    }

    private int placedTiles() {
        Grid grid = game.getGrid();
        int placed = 0;
        for (int x = 0; x < grid.getWidth(); x++) {
            for (int y = 0; y < grid.getHeight(); y++) {
                placed += grid.getSpot(x, y).isOccupied() ? 1 : 0;
            }
        }
        return placed;
    }

    private Tile give(Player player, TileType type) {
        for (Tile tile : List.copyOf(player.getHandOfTiles())) {
            player.dropTile(tile);
        }
        Tile tile = new Tile(type);
        assertTrue(player.addTile(tile));
        return tile;
    }
}
