package carcassonne.model.tile;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import carcassonne.model.grid.GridDirection;
import carcassonne.model.terrain.TerrainType;
import carcassonne.settings.GameSettings;

/**
 * Checks the Inns and Cathedrals tile types against the printed tiles: how many separate fields, cities and roads each
 * one has and which tiles share their terrain with a base tile.
 */
class InnsAndCathedralsTilesTest {

    @ParameterizedTest(name = "{0} has {1} fields, {2} cities and {3} roads")
    @CsvSource({"CathedralCenter,0,1,0", "MonasteryRoadPair,2,0,2", "CastleTriple,1,3,0", "CastleEdgeAndSide,1,2,0", "CastleWedge,2,1,0",
            "CastleEdgeEntry,2,1,1", "CastleTubeEntriesPennant,4,1,2", "CastleEdgeEntryInn,2,1,1", "CastleWallCurveInn,2,1,1",
            "CastleEdgeRoadInnPennant,2,1,1", "RoadJunctionSmallInn,3,0,3", "RoadInn,2,0,1", "RoadCurveInn,2,0,1", "CastleSidesQuad,1,4,0",
            "CastleWallEntry,2,1,1", "CastleCrossing,4,2,2", "RoadCurves,3,0,2"})
    @DisplayName("Terrain areas match the printed tile, the road curves have a small field inside each bend")
    void areasTest(String name, int fields, int cities, int roads) {
        Tile tile = new Tile(TileType.valueOf(name));
        assertEquals(fields, areas(tile, TerrainType.FIELDS), "fields");
        assertEquals(cities, areas(tile, TerrainType.CASTLE), "cities");
        assertEquals(roads, areas(tile, TerrainType.ROAD), "roads");
    }

    @Test
    @DisplayName("Inn tiles with a base twin only add the inn")
    void twinTest() {
        assertSameTerrain(TileType.CastleWallCurveLeft, TileType.CastleWallCurveInn, 0);
        assertSameTerrain(TileType.RoadJunctionSmall, TileType.RoadJunctionSmallInn, 0);
        assertSameTerrain(TileType.RoadCurve, TileType.RoadCurveInn, 0);
        assertSameTerrain(TileType.Road, TileType.RoadInn, 1);
        assertSameTerrain(TileType.CastleEdgeRoad, TileType.CastleEdgeRoadInnPennant, 1);
        assertSameTerrain(TileType.CastleTubeEntries, TileType.CastleTubeEntriesPennant, 0);
    }

    @Test
    @DisplayName("Marks and emblems")
    void marksTest() {
        assertTrue(TileType.CathedralCenter.hasMark(TileMark.CATHEDRAL));
        assertTrue(!new Tile(TileType.CathedralCenter).hasEmblem());
        for (TileType type : List.of(TileType.CastleEdgeEntryInn, TileType.CastleWallCurveInn, TileType.CastleEdgeRoadInnPennant,
                TileType.RoadJunctionSmallInn, TileType.RoadInn, TileType.RoadCurveInn)) {
            assertTrue(type.hasMark(TileMark.INN), type.name());
        }
        for (TileType type : List.of(TileType.CastleEdgeAndSide, TileType.CastleTubeEntriesPennant, TileType.CastleEdgeRoadInnPennant)) {
            assertTrue(type.hasMark(TileMark.PRINTED_EMBLEM), type.name());
            assertTrue(new Tile(type).hasEmblem(), type.name());
        }
    }

    @Test
    @DisplayName("Every image of the new tiles is a 500 by 500 picture")
    void imageTest() throws IOException {
        for (TileType type : List.of(TileType.CathedralCenter, TileType.MonasteryRoadPair, TileType.CastleTriple, TileType.CastleEdgeAndSide,
                TileType.CastleWedge, TileType.CastleEdgeEntry, TileType.CastleTubeEntriesPennant, TileType.CastleEdgeEntryInn,
                TileType.CastleWallCurveInn, TileType.CastleEdgeRoadInnPennant, TileType.RoadJunctionSmallInn, TileType.RoadInn,
                TileType.RoadCurveInn, TileType.CastleCrossing, TileType.RoadCurves)) {
            int expected = type == TileType.CathedralCenter ? 1 : 4;
            assertEquals(expected, TileUtil.rotationLimitFor(type), type.name());
            for (int rotation = 0; rotation < expected; rotation++) {
                try (InputStream stream = getClass().getClassLoader()
                        .getResourceAsStream(GameSettings.TILE_FOLDER_PATH + type.getImageName() + rotation + GameSettings.TILE_FILE_TYPE)) {
                    BufferedImage image = ImageIO.read(stream);
                    assertEquals(500, image.getWidth(), type.name());
                    assertEquals(500, image.getHeight(), type.name());
                }
            }
        }
    }

    private void assertSameTerrain(TileType base, TileType other, int turnsRight) {
        Tile tile = new Tile(other);
        for (int i = 0; i < turnsRight; i++) {
            tile.rotateRight();
        }
        for (GridDirection direction : GridDirection.values()) {
            assertEquals(new Tile(base).getTerrain(direction), tile.getTerrain(direction), other + " at " + direction);
        }
    }

    // counts the connected groups of one terrain on the tile
    private int areas(Tile tile, TerrainType terrain) {
        List<GridDirection> remaining = new ArrayList<>();
        for (GridDirection direction : GridDirection.values()) {
            if (tile.getTerrain(direction) == terrain) {
                remaining.add(direction);
            }
        }
        int areas = 0;
        while (!remaining.isEmpty()) {
            GridDirection start = remaining.removeFirst();
            remaining.removeIf(it -> tile.hasConnection(start, it) || tile.hasConnection(it, start));
            areas++;
        }
        return areas;
    }
}
