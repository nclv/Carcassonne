package carcassonne.model.tile;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Checks the official preset against the 72 tiles of the base game and its 10 emblems.
 */
class OfficialPresetTest {
    private static final int OFFICIAL_TILES = 72;
    private static final int OFFICIAL_EMBLEMS = 10;
    private TileDistribution distribution;

    @BeforeEach
    void setUp() {
        distribution = new TileDistribution();
        TileDistributionPreset.OFFICIAL.applyTo(distribution);
    }

    @Test
    @DisplayName("The stack plus the start tile are the 72 tiles of the base game.")
    void totalTest() {
        int total = TileType.validTiles().stream().mapToInt(distribution::getQuantity).sum();
        assertEquals(OFFICIAL_TILES, total + 1); // the grid adds the start tile, a wall tile with a road
    }

    @Test
    @DisplayName("The base game has ten emblems on the right tiles.")
    void emblemTest() {
        int emblems = 0;
        for (TileType type : TileType.validTiles()) {
            if (new Tile(type).hasEmblem()) {
                emblems += distribution.getQuantity(type);
            }
        }
        assertEquals(OFFICIAL_EMBLEMS, emblems);
    }

    @Test
    @DisplayName("Tiles with the same terrain split into emblem and plain tiles.")
    void variantTest() {
        assertEquals(3, quantityOf(TileType.CastleCenterEntry, TileType.CastleCenterEntryPlain));
        assertEquals(4, quantityOf(TileType.CastleCenterSide, TileType.CastleCenterSidePlain));
        assertEquals(3, quantityOf(TileType.CastleTube, TileType.CastleTubePennant));
        assertEquals(5, quantityOf(TileType.CastleEdge, TileType.CastleEdgePennant));
        assertEquals(5, quantityOf(TileType.CastleEdgeRoad, TileType.CastleEdgeRoadPennant));
        assertTrue(new Tile(TileType.CastleCenterEntry).hasEmblem());
        assertFalse(new Tile(TileType.CastleCenterEntryPlain).hasEmblem());
        assertTrue(new Tile(TileType.CastleEdgePennant).hasEmblem());
        assertFalse(new Tile(TileType.CastleEdge).hasEmblem());
    }

    @Test
    @DisplayName("The official set has the monasteries and no homebrew tiles.")
    void contentTest() {
        assertEquals(4, distribution.getQuantity(TileType.Monastery));
        assertEquals(2, distribution.getQuantity(TileType.MonasteryRoad));
        assertEquals(0, distribution.getQuantity(TileType.MonasteryCastle));
        assertEquals(0, distribution.getQuantity(TileType.CastleMini));
        assertEquals(0, distribution.getQuantity(TileType.RoadCrossSmall));
    }

    @Test
    @DisplayName("Variants have the terrain and the image of their original, and are not in the default stack.")
    void variantLookTest() {
        for (TileType type : TileType.validTiles()) {
            if (type.isVariant()) {
                TileType original = TileType.valueOf(type.getImageName());
                assertEquals(0, type.getAmount(), type.name());
                assertEquals(Arrays.asList(original.getTerrain()), Arrays.asList(type.getTerrain()), type.name());
                assertEquals(TileUtil.rotationLimitFor(original), TileUtil.rotationLimitFor(type), type.name());
                assertTrue(TileType.selectableTiles().contains(type), type.name());
            }
        }
        assertFalse(TileType.enabledTiles().contains(TileType.CastleEdgePennant));
    }

    private int quantityOf(TileType first, TileType second) {
        return distribution.getQuantity(first) + distribution.getQuantity(second);
    }
}
