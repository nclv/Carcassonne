package carcassonne;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import carcassonne.model.tile.Tile;
import carcassonne.model.tile.TileDistribution;
import carcassonne.model.tile.TileStack;

/**
 * Tests that a seed determines the order and the rotation of the tiles of a {@link TileStack}.
 */
class TileStackSeedTest {

    @Test
    @DisplayName("The same seed creates the same stack")
    void testSameSeed() {
        assertEquals(drawAll(new TileStack(new TileDistribution(), 1, 42L)), drawAll(new TileStack(new TileDistribution(), 1, 42L)));
    }

    @Test
    @DisplayName("Different seeds create different stacks")
    void testDifferentSeeds() {
        assertNotEquals(drawAll(new TileStack(new TileDistribution(), 1, 1L)), drawAll(new TileStack(new TileDistribution(), 1, 2L)));
    }

    private static List<String> drawAll(TileStack stack) {
        List<String> tiles = new ArrayList<>();
        while (!stack.isEmpty()) {
            Tile tile = stack.drawTile();
            tiles.add(tile.getType() + " " + tile.getRotation());
        }
        return tiles;
    }
}
