package carcassonne.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import carcassonne.model.grid.CastleAndRoadPattern;
import carcassonne.model.grid.Grid;
import carcassonne.model.grid.GridDirection;
import carcassonne.model.terrain.TerrainType;
import carcassonne.model.tile.Tile;
import carcassonne.model.tile.TileRotation;
import carcassonne.model.tile.TileType;
import carcassonne.multiplayer.EventEncoder;
import carcassonne.settings.GameSettings;

/**
 * The king goes to the player who completes a castle bigger than all before, the robber likewise for roads, and both
 * give one point per completed castle or road at the end.
 */
class KingAndRobberTest {
    private Player first;
    private Player second;
    private KingAndRobber tokens;

    @BeforeEach
    void setUp() {
        GameSettings settings = new GameSettings();
        first = new Player(0, settings);
        second = new Player(1, settings);
        tokens = new KingAndRobber();
    }

    @Test
    @DisplayName("Only a bigger castle takes the king, a road never does.")
    void kingTest() {
        Grid grid = new Grid(3, 3, true);
        place(grid, TileType.CastleEdge, TileRotation.TILTED_RIGHT, 1, 0);
        place(grid, TileType.CastleWall, TileRotation.TILTED_LEFT, 2, 0);
        CastleAndRoadPattern big = new CastleAndRoadPattern(grid.getFoundation(), GridDirection.NORTH, TerrainType.CASTLE);
        assertEquals(3, big.getSize());

        tokens.patternsCompleted(List.of(big), first);
        assertEquals(first, tokens.getKing().orElseThrow());
        assertTrue(tokens.getRobber().isEmpty());

        Grid small = new Grid(1, 3, true);
        place(small, TileType.CastleWall, TileRotation.UPSIDE_DOWN, 0, 0);
        CastleAndRoadPattern pair = new CastleAndRoadPattern(small.getFoundation(), GridDirection.NORTH, TerrainType.CASTLE);
        assertEquals(2, pair.getSize());
        tokens.patternsCompleted(List.of(pair), second);
        assertEquals(first, tokens.getKing().orElseThrow(), "A smaller castle must not take the king.");
    }

    @Test
    @DisplayName("The tokens show on their holders and reach the other side in the score line.")
    void flagTest() {
        Grid grid = new Grid(5, 3, true);
        place(grid, TileType.Road, TileRotation.TILTED_LEFT, 1, 1);
        place(grid, TileType.MonasteryRoad, TileRotation.TILTED_LEFT, 0, 1);
        place(grid, TileType.MonasteryRoad, TileRotation.TILTED_RIGHT, 3, 1);
        CastleAndRoadPattern road = new CastleAndRoadPattern(grid.getFoundation(), GridDirection.WEST, TerrainType.ROAD);
        tokens.patternsCompleted(List.of(road), second);
        assertTrue(second.hasRobber());
        assertFalse(second.hasKing());
        assertFalse(first.hasRobber());

        List<String> lines = new ArrayList<>();
        GameSettings settings = new GameSettings();
        new EventEncoder(lines::add, settings).updateScore(second);
        new EventEncoder(lines::add, settings).updateScore(first);
        assertTrue(lines.get(0).endsWith(" 0 0 0 false true"), lines.get(0));
        assertFalse(lines.get(1).contains("true") || lines.get(1).contains("false"), lines.get(1));
    }

    @Test
    @DisplayName("The robber goes to the completer of a road and scores the completed roads at the end.")
    void robberTest() {
        Grid grid = new Grid(5, 3, true);
        place(grid, TileType.Road, TileRotation.TILTED_LEFT, 1, 1);
        place(grid, TileType.MonasteryRoad, TileRotation.TILTED_LEFT, 0, 1);
        place(grid, TileType.MonasteryRoad, TileRotation.TILTED_RIGHT, 3, 1);
        CastleAndRoadPattern road = new CastleAndRoadPattern(grid.getFoundation(), GridDirection.WEST, TerrainType.ROAD);
        assertTrue(road.isComplete());

        tokens.patternsCompleted(List.of(road), second);
        tokens.scoreEnd(List.of(road));

        assertEquals(second, tokens.getRobber().orElseThrow());
        assertEquals(1, second.getScore());
        assertEquals(0, first.getScore());
    }

    @Test
    @DisplayName("The king scores one point per completed castle at the end and nothing without a king.")
    void endScoreTest() {
        Grid grid = new Grid(3, 3, true);
        place(grid, TileType.CastleEdge, TileRotation.TILTED_RIGHT, 1, 0);
        place(grid, TileType.CastleWall, TileRotation.TILTED_LEFT, 2, 0);
        CastleAndRoadPattern castle = new CastleAndRoadPattern(grid.getFoundation(), GridDirection.NORTH, TerrainType.CASTLE);

        tokens.scoreEnd(List.of(castle));
        assertEquals(0, first.getScore());

        tokens.patternsCompleted(List.of(castle), first);
        tokens.scoreEnd(List.of(castle));
        assertEquals(1, first.getScore());
    }

    private void place(Grid grid, TileType type, TileRotation rotation, int x, int y) {
        Tile tile = new Tile(type);
        tile.rotateTo(rotation);
        assertTrue(grid.place(x, y, tile));
    }
}
