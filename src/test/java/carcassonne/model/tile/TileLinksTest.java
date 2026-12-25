package carcassonne.model.tile;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import carcassonne.model.grid.CastleAndRoadPattern;
import carcassonne.model.grid.Grid;
import carcassonne.model.grid.GridDirection;
import carcassonne.model.grid.GridSpot;
import carcassonne.model.terrain.TerrainType;

/**
 * Checks the tile types whose cities, roads and fields are not the ones that the terrain around the middle gives:
 * cities and roads that cross on a bridge, a field between two cities and the pennant of only one of two cities.
 */
class TileLinksTest {

    @ParameterizedTest(name = "{0} has {1} fields, {2} cities and {3} roads")
    @CsvSource({"CastleBridgeQuadPennant,4,2,0", "CastleBridgeSidePennant,3,2,0", "CastleTubeGatesPennant,3,1,1", "CastleTubeBaseCloth,2,2,0",
            "CastleTubeBaseWine,2,2,0", "RoadCrossing,4,0,2", "CastleCornerRoadEnds,3,2,2", "CastleGateCurveLeft,3,1,1", "CastleGateCurveRight,3,1,1",
            "RoadCurves,3,0,2", "RiverRoadCurve,3,0,1", "GoldMonasteryCurve,2,0,1", "GoldMonasteryCastle,1,1,0", "GoldMonasteryCastleRoad,2,1,1",
            "GoldMonasteryRoads,3,0,2", "GoldRoadCurves,3,0,2", "GoldCastleEdgeRoad,2,1,1", "GoldCastleTubeRoads,4,1,1", "GoldRoadCrossing,4,0,2"})
    @DisplayName("Terrain areas match the printed tile")
    void areasTest(String name, int fields, int cities, int roads) {
        Tile tile = new Tile(TileType.valueOf(name));
        assertEquals(fields, areas(tile, TerrainType.FIELDS), "fields");
        assertEquals(cities, areas(tile, TerrainType.CASTLE), "cities");
        assertEquals(roads, areas(tile, TerrainType.ROAD), "roads");
    }

    @Test
    @DisplayName("The cities of a bridge tile and the roads of a crossing stay apart")
    void connectionsTest() {
        Tile bridge = new Tile(TileType.CastleBridgeQuadPennant);
        assertTrue(bridge.hasConnection(GridDirection.NORTH, GridDirection.SOUTH));
        assertTrue(bridge.hasConnection(GridDirection.WEST, GridDirection.EAST));
        assertFalse(bridge.hasConnection(GridDirection.NORTH, GridDirection.WEST));
        assertFalse(bridge.hasConnection(GridDirection.SOUTH, GridDirection.EAST));

        Tile crossing = new Tile(TileType.RoadCrossing);
        assertTrue(crossing.hasConnection(GridDirection.NORTH, GridDirection.SOUTH));
        assertTrue(crossing.hasConnection(GridDirection.EAST, GridDirection.WEST));
        assertFalse(crossing.hasConnection(GridDirection.NORTH, GridDirection.EAST));

        Tile tube = new Tile(TileType.CastleTubeBaseWine);
        assertTrue(tube.hasConnection(GridDirection.WEST, GridDirection.EAST));
        assertFalse(tube.hasConnection(GridDirection.SOUTH, GridDirection.EAST));
        assertTrue(tube.hasConnection(GridDirection.SOUTH_EAST, GridDirection.SOUTH_WEST), "The field between the tube and the small city");
        assertFalse(tube.hasConnection(GridDirection.SOUTH_EAST, GridDirection.NORTH_EAST));
    }

    @Test
    @DisplayName("A group turns with the tile, and turning back gives the tile again")
    void rotationTest() {
        Tile tile = new Tile(TileType.CastleBridgeSidePennant);
        assertTrue(tile.hasConnection(GridDirection.WEST, GridDirection.EAST));
        tile.rotateRight();
        assertTrue(tile.hasConnection(GridDirection.NORTH, GridDirection.SOUTH), "The city tube is upright");
        assertFalse(tile.hasConnection(GridDirection.EAST, GridDirection.NORTH), "The small city is on the east side");
        assertEquals(TerrainType.CASTLE, tile.getTerrain(GridDirection.EAST));
        tile.rotateLeft();
        assertTrue(tile.hasConnection(GridDirection.WEST, GridDirection.EAST));
        assertFalse(tile.hasConnection(GridDirection.NORTH, GridDirection.EAST));

        for (TileType type : List.of(TileType.RoadCurves, TileType.RoadCrossing, TileType.CastleTubeGatesPennant, TileType.CastleTubeBaseCloth,
                TileType.RiverRoadCurve)) {
            Tile turned = new Tile(type);
            for (int i = 0; i < 4; i++) {
                turned.rotateRight();
            }
            Tile original = new Tile(type);
            for (GridDirection from : GridDirection.values()) {
                for (GridDirection to : GridDirection.values()) {
                    assertEquals(original.hasConnection(from, to), turned.hasConnection(from, to), type + " " + from + " " + to);
                }
            }
        }
    }

    @Test
    @DisplayName("A group has one meeple spot, so the player does not choose between two places on the same road")
    void meepleSpotsTest() {
        Tile crossing = new Tile(TileType.RoadCrossing);
        int spots = 0;
        for (GridDirection position : GridDirection.values()) {
            spots += crossing.hasMeepleSpot(position) ? 1 : 0;
        }
        assertEquals(6, spots, "Two roads and four fields");

        Tile bridge = new Tile(TileType.CastleBridgeQuadPennant);
        assertTrue(bridge.hasMeepleSpot(GridDirection.CENTER), "The city tube");
        assertTrue(bridge.hasMeepleSpot(GridDirection.NORTH), "The city on the bridge");
        assertFalse(bridge.hasMeepleSpot(GridDirection.SOUTH), "It is the same city");
    }

    @Test
    @DisplayName("Only the city with the printed pennant gets the emblem")
    void emblemTest() {
        Tile tile = new Tile(TileType.CastleEdgeAndSide);
        assertEquals(1, tile.getEmblems(GridDirection.NORTH));
        assertEquals(1, tile.getEmblems(GridDirection.WEST));
        assertEquals(0, tile.getEmblems(GridDirection.SOUTH));

        Tile bridge = new Tile(TileType.CastleBridgeQuadPennant);
        assertEquals(1, bridge.getEmblems(GridDirection.NORTH));
        assertEquals(1, bridge.getEmblems(GridDirection.SOUTH));
        assertEquals(0, bridge.getEmblems(GridDirection.WEST));
        bridge.rotateRight();
        assertEquals(1, bridge.getEmblems(GridDirection.EAST), "The city with the pennant turned with the tile");
        assertEquals(0, bridge.getEmblems(GridDirection.NORTH));

        assertEquals(2, new Tile(TileType.CastleDoublePennant).getEmblems(GridDirection.NORTH), "One city, so all emblems are in it");
    }

    @Test
    @DisplayName("A road over a bridge is one road with the roads on both sides")
    void bridgeRoadTest() {
        Grid grid = new Grid(7, 7, true, TileType.RoadCrossing);
        GridSpot crossing = grid.getFoundation();
        assertTrue(grid.place(crossing.getX(), crossing.getY() - 1, facing(TileType.RoadEnd, GridDirection.SOUTH, TerrainType.ROAD)));
        assertTrue(grid.place(crossing.getX(), crossing.getY() + 1, facing(TileType.RoadEnd, GridDirection.NORTH, TerrainType.ROAD)));

        CastleAndRoadPattern upright = new CastleAndRoadPattern(crossing, GridDirection.NORTH, TerrainType.ROAD);
        upright.removeTileTags();
        assertEquals(3, upright.getSize(), "The ends and the crossing");
        assertTrue(upright.isComplete());
        assertEquals(3, upright.getPatternScore());

        CastleAndRoadPattern across = new CastleAndRoadPattern(crossing, GridDirection.EAST, TerrainType.ROAD);
        across.removeTileTags();
        assertEquals(1, across.getSize(), "The other road does not use the bridge");
        assertFalse(across.isComplete());
    }

    @Test
    @DisplayName("The city without the pennant is not worth more")
    void emblemScoreTest() {
        Grid grid = new Grid(7, 7, true, TileType.CastleEdgeAndSide);
        GridSpot start = grid.getFoundation();
        assertTrue(grid.place(start.getX(), start.getY() + 1, facing(TileType.CastleWall, GridDirection.NORTH, TerrainType.CASTLE)));

        CastleAndRoadPattern small = new CastleAndRoadPattern(start, GridDirection.SOUTH, TerrainType.CASTLE);
        small.removeTileTags();
        assertTrue(small.isComplete());
        assertEquals(0, small.getEmblemCount());
        assertEquals(4, small.getPatternScore(), "Two tiles of two points");

        CastleAndRoadPattern large = new CastleAndRoadPattern(start, GridDirection.NORTH, TerrainType.CASTLE);
        large.removeTileTags();
        assertEquals(1, large.getEmblemCount());
        assertEquals(1, large.getSize());
    }

    // a tile turned until the terrain at a side is the given terrain
    private Tile facing(TileType type, GridDirection side, TerrainType terrain) {
        Tile tile = new Tile(type);
        for (int turns = 0; turns < 4 && tile.getTerrain(side) != terrain; turns++) {
            tile.rotateRight();
        }
        return tile;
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
