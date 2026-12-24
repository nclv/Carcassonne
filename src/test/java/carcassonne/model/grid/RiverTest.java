package carcassonne.model.grid;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import carcassonne.model.terrain.TerrainType;
import carcassonne.model.tile.Expansion;
import carcassonne.model.tile.Tile;
import carcassonne.model.tile.TileDistribution;
import carcassonne.model.tile.TileDistributionPreset;
import carcassonne.model.tile.TileRotation;
import carcassonne.model.tile.TileStack;
import carcassonne.model.tile.TileType;

/**
 * Checks the river: the tile types, the continuation of the river on the grid and the order of the stack.
 */
class RiverTest {
    private static final boolean ALLOW_ENCLAVES = true;

    @ParameterizedTest(name = "{0} has {1} fields, {2} cities and {3} roads")
    @CsvSource({"RiverSpring,1,0,0", "RiverLake,1,0,0", "RiverCastles,2,2,0", "RiverCastleRoad,4,1,1", "RiverMonasteryRoad,3,0,1",
            "RiverRoadCross,4,0,1", "RiverStraight,2,0,0", "RiverCastleCurve,2,1,0", "RiverRoadCurve,4,0,1", "RiverCurve,2,0,0"})
    @DisplayName("Terrain areas match the printed tile, the road curve has one field more because its bend and the river share the middle")
    void areasTest(String name, int fields, int cities, int roads) {
        Tile tile = new Tile(TileType.valueOf(name));
        assertEquals(fields, areas(tile, TerrainType.FIELDS), "fields");
        assertEquals(cities, areas(tile, TerrainType.CASTLE), "cities");
        assertEquals(roads, areas(tile, TerrainType.ROAD), "roads");
    }

    @Test
    @DisplayName("Nothing can be placed on a river")
    void noMeepleOnRiverTest() {
        Tile tile = new Tile(TileType.RiverStraight);
        assertFalse(tile.hasMeepleSpot(GridDirection.EAST));
        assertFalse(tile.hasMeepleSpot(GridDirection.WEST));
        assertTrue(tile.hasMeepleSpot(GridDirection.NORTH));
    }

    @Test
    @DisplayName("The river continues from the spring, and a river tile needs the river to connect to")
    void continuationTest() {
        Grid grid = new Grid(7, 7, ALLOW_ENCLAVES, TileType.RiverSpring);
        GridSpot spring = grid.getFoundation();
        int x = spring.getX();
        int y = spring.getY();
        assertFalse(grid.place(x - 1, y, tile(TileType.RiverStraight, TileRotation.UP)), "The spring has no river towards the west.");
        assertFalse(grid.place(x, y + 1, tile(TileType.RiverStraight, TileRotation.UP)), "A river tile must meet the river with a river end.");
        assertFalse(grid.place(x + 1, y, tile(TileType.CastleWall, TileRotation.UP)), "Other tiles do not fit to the river end.");
        assertTrue(grid.place(x + 1, y, tile(TileType.RiverStraight, TileRotation.UP)));
    }

    @Test
    @DisplayName("The river must not turn back towards its spring")
    void uTurnTest() {
        Grid grid = new Grid(9, 9, ALLOW_ENCLAVES, TileType.RiverSpring);
        int x = grid.getFoundation().getX();
        int y = grid.getFoundation().getY();
        assertTrue(grid.place(x + 1, y, tile(TileType.RiverCurve, TileRotation.UP)), "A curve from west to south is fine.");
        assertFalse(grid.place(x + 1, y + 1, tile(TileType.RiverCurve, TileRotation.TILTED_RIGHT)), "A curve from north to west flows back.");
        assertTrue(grid.place(x + 1, y + 1, tile(TileType.RiverCurve, TileRotation.UPSIDE_DOWN)), "A curve from north to east is an S bend.");
    }

    @Test
    @DisplayName("The spring starts the game and the stack has the river first, ending with the lake")
    void stackOrderTest() {
        TileDistribution distribution = new TileDistribution();
        TileDistributionPreset.OFFICIAL_RIVER.applyTo(distribution);
        assertEquals(TileType.RiverSpring, distribution.getFoundationType());
        assertEquals(TileType.CastleWallRoad, new TileDistribution().getFoundationType());
        assertTrue(Expansion.RIVER.isIncludedIn(distribution::getQuantity));

        TileStack stack = new TileStack(distribution, 1, 5L);
        List<TileType> drawn = new ArrayList<>();
        for (int i = 0; i < 11; i++) {
            drawn.add(stack.drawTile().getType());
        }
        assertEquals(TileType.RiverLake, drawn.getLast());
        assertTrue(drawn.stream().allMatch(it -> it.containsTerrain(TerrainType.RIVER)), "The first 11 tiles are the river without the spring.");
        assertFalse(drawn.contains(TileType.RiverSpring));
        assertFalse(stack.drawTile().getType().containsTerrain(TerrainType.RIVER), "The river is over after the lake.");
    }

    private Tile tile(TileType type, TileRotation rotation) {
        Tile tile = new Tile(type);
        tile.rotateTo(rotation);
        return tile;
    }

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
