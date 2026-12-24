package carcassonne.model.grid;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import carcassonne.model.terrain.TerrainType;
import carcassonne.model.tile.Tile;
import carcassonne.model.tile.TileRotation;
import carcassonne.model.tile.TileType;

/**
 * Scoring of inns and cathedrals: a finished road with an inn scores two points per tile, a finished castle with a
 * cathedral three points per tile and emblem, and both score nothing when unfinished.
 */
class InnsAndCathedralsScoringTest {
    private static final boolean ALLOW_ENCLAVES = true;

    @Test
    @DisplayName("A finished road with an inn scores 2 points per tile.")
    void testFinishedInnRoad() {
        Grid grid = new Grid(5, 3, ALLOW_ENCLAVES);
        place(grid, TileType.RoadInn, TileRotation.UP, 1, 1);
        place(grid, TileType.MonasteryRoad, TileRotation.TILTED_LEFT, 0, 1); // road to the east
        place(grid, TileType.MonasteryRoad, TileRotation.TILTED_RIGHT, 3, 1); // road to the west

        CastleAndRoadPattern road = new CastleAndRoadPattern(grid.getFoundation(), GridDirection.WEST, TerrainType.ROAD);

        assertTrue(road.isComplete());
        assertEquals(4, road.getSize());
        assertEquals(8, road.getPatternScore());
    }

    @Test
    @DisplayName("An unfinished road with an inn scores its tiles like any road, or nothing with the old rule.")
    void testUnfinishedInnRoad() {
        Grid grid = new Grid(5, 3, ALLOW_ENCLAVES);
        place(grid, TileType.RoadInn, TileRotation.UP, 1, 1);
        place(grid, TileType.MonasteryRoad, TileRotation.TILTED_LEFT, 0, 1);
        CastleAndRoadPattern road = new CastleAndRoadPattern(grid.getFoundation(), GridDirection.WEST, TerrainType.ROAD);
        assertFalse(road.isComplete());
        assertEquals(3, road.getPatternScore());

        grid.setLegacyInnsAndCathedrals(true);
        CastleAndRoadPattern legacyRoad = new CastleAndRoadPattern(grid.getFoundation(), GridDirection.WEST, TerrainType.ROAD);
        assertEquals(0, legacyRoad.getPatternScore());

        Grid plain = new Grid(5, 3, ALLOW_ENCLAVES);
        place(plain, TileType.Road, TileRotation.TILTED_LEFT, 1, 1);
        place(plain, TileType.MonasteryRoad, TileRotation.TILTED_LEFT, 0, 1);
        CastleAndRoadPattern plainRoad = new CastleAndRoadPattern(plain.getFoundation(), GridDirection.WEST, TerrainType.ROAD);
        assertEquals(3, plainRoad.getPatternScore());
    }

    @Test
    @DisplayName("A finished castle with a cathedral scores 3 points per tile.")
    void testFinishedCathedral() {
        Grid grid = new Grid(5, 5, ALLOW_ENCLAVES);
        place(grid, TileType.CathedralCenter, TileRotation.UP, 2, 1);
        place(grid, TileType.CastleWall, TileRotation.UPSIDE_DOWN, 2, 0);
        place(grid, TileType.CastleWall, TileRotation.TILTED_RIGHT, 1, 1);
        place(grid, TileType.CastleWall, TileRotation.TILTED_LEFT, 3, 1);

        CastleAndRoadPattern castle = new CastleAndRoadPattern(grid.getFoundation(), GridDirection.NORTH, TerrainType.CASTLE);

        assertTrue(castle.isComplete());
        assertEquals(5, castle.getSize());
        assertEquals(15, castle.getPatternScore());
    }

    @Test
    @DisplayName("An unfinished castle with a cathedral scores like any unfinished castle, or nothing with the old rule.")
    void testUnfinishedCathedral() {
        Grid grid = new Grid(5, 5, ALLOW_ENCLAVES);
        place(grid, TileType.CathedralCenter, TileRotation.UP, 2, 1);
        place(grid, TileType.CastleWall, TileRotation.UPSIDE_DOWN, 2, 0);
        place(grid, TileType.CastleWall, TileRotation.TILTED_RIGHT, 1, 1);

        CastleAndRoadPattern castle = new CastleAndRoadPattern(grid.getFoundation(), GridDirection.NORTH, TerrainType.CASTLE);

        assertFalse(castle.isComplete());
        assertEquals(4, castle.getPatternScore(), "One point per tile.");

        grid.setLegacyInnsAndCathedrals(true);
        CastleAndRoadPattern legacy = new CastleAndRoadPattern(grid.getFoundation(), GridDirection.NORTH, TerrainType.CASTLE);
        assertEquals(0, legacy.getPatternScore());
    }

    @Test
    @DisplayName("The inn of a small junction counts for the two roads next to the field side, not for the road opposite of it.")
    void testJunctionInnSide() {
        Tile tile = new Tile(TileType.RoadJunctionSmallInn);
        assertTrue(tile.hasInnAt(GridDirection.EAST));
        assertTrue(tile.hasInnAt(GridDirection.WEST));
        assertFalse(tile.hasInnAt(GridDirection.SOUTH));
        assertFalse(tile.hasInnAt(GridDirection.NORTH));
        tile.rotateRight();
        assertTrue(tile.hasInnAt(GridDirection.SOUTH));
        assertTrue(tile.hasInnAt(GridDirection.NORTH));
        assertFalse(tile.hasInnAt(GridDirection.WEST));
    }

    private void place(Grid grid, TileType type, TileRotation rotation, int x, int y) {
        Tile tile = new Tile(type);
        tile.rotateTo(rotation);
        assertTrue(grid.place(x, y, tile), "Tile " + type + " should be placeable at " + x + "|" + y + "!");
    }
}
