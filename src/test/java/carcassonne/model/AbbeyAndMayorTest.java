package carcassonne.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import carcassonne.control.replay.GameRecord;
import carcassonne.control.state.StatePlacing;
import carcassonne.model.grid.CastleAndRoadPattern;
import carcassonne.model.grid.Grid;
import carcassonne.model.grid.GridDirection;
import carcassonne.model.grid.GridSpot;
import carcassonne.model.grid.MonasteryPattern;
import carcassonne.model.terrain.TerrainType;
import carcassonne.model.tile.Expansion;
import carcassonne.model.tile.Tile;
import carcassonne.model.tile.TileRotation;
import carcassonne.model.tile.TileStack;
import carcassonne.model.tile.TileType;
import carcassonne.settings.GameSettings;
import carcassonne.testutils.TestGame;

/**
 * The abbey tile and the mayor of the Abbey and Mayor expansion.
 */
class AbbeyAndMayorTest {

    private static GameSettings settingsWithExpansion() {
        GameSettings settings = new GameSettings();
        Expansion.ABBEY_AND_MAYOR.addTo(settings.getTileDistribution());
        return settings;
    }

    @Test
    @DisplayName("Only games with the expansion give every player an abbey and a mayor")
    void supplyTest() {
        Player without = new Player(0, new GameSettings());
        assertFalse(without.hasAbbey());
        assertFalse(without.hasSpecialMeeple(MeepleKind.MAYOR));

        GameSettings settings = settingsWithExpansion();
        Player player = new Player(0, settings);
        assertTrue(player.hasAbbey());
        assertTrue(player.getAbbey().isAbbey());
        assertTrue(player.hasSpecialMeeple(MeepleKind.MAYOR));
        Meeple mayor = player.getMeeple(MeepleKind.MAYOR);
        assertTrue(mayor.isMayor());
        assertEquals(GameSettings.MAXIMAL_MEEPLES, player.getFreeMeeples(), "The mayor is not one of the standard meeples.");
        assertFalse(player.hasSpecialMeeple(MeepleKind.MAYOR));
        mayor.setLocation(new Grid(3, 3, true).getFoundation());
        mayor.removePlacement();
        assertTrue(player.hasSpecialMeeple(MeepleKind.MAYOR));
    }

    @Test
    @DisplayName("The stack has the twelve land tiles but not the abbey")
    void stackTest() {
        GameSettings settings = new GameSettings();
        int before = new TileStack(settings.getTileDistribution(), 1, 1L).getSize();
        Expansion.ABBEY_AND_MAYOR.addTo(settings.getTileDistribution());
        TileStack stack = new TileStack(settings.getTileDistribution(), 1, 1L);
        assertEquals(before + 12, stack.getSize());
        int abbeys = 0;
        while (!stack.isEmpty()) {
            abbeys += stack.drawTile().isAbbey() ? 1 : 0;
        }
        assertEquals(0, abbeys);
    }

    @Test
    @DisplayName("Every tile of the expansion can be created and has the emblems of its art")
    void tilesTest() {
        for (TileType type : Expansion.ABBEY_AND_MAYOR.getTiles().keySet()) {
            assertFalse(new Tile(type).getPossibleRotations().isEmpty(), type + " needs images");
        }
        assertEquals(1, new Tile(TileType.Abbey).getPossibleRotations().size());
        assertEquals(2, new Tile(TileType.CastleDoublePennant).getEmblems());
        assertEquals(1, new Tile(TileType.CastleArmsPennant).getEmblems());
        assertEquals(0, new Tile(TileType.CastleGateRoadLeft).getEmblems());
        assertEquals(TerrainType.MONASTERY, new Tile(TileType.Abbey).getTerrain(GridDirection.CENTER));
    }

    @Test
    @DisplayName("The abbey only fits into a hole with a tile on every side, whatever the tiles show")
    void holeTest() {
        Grid grid = new Grid(7, 7, true);
        Tile abbey = new Tile(TileType.Abbey);
        assertFalse(grid.hasHole());
        buildHole(grid);
        assertTrue(grid.hasHole());
        assertTrue(grid.getSpot(4, 3).isHole());
        assertTrue(grid.getSpot(4, 3).isPlaceable(abbey, true));
        assertFalse(grid.getSpot(1, 1).isPlaceable(abbey, true), "There is no tile next to it");
        assertFalse(grid.getSpot(2, 2).isPlaceable(abbey, true), "Only some sides have tiles");
        assertTrue(grid.place(4, 3, abbey));
        assertFalse(grid.hasHole());
    }

    @Test
    @DisplayName("The abbey closes the road next to it without being part of it, and works as a monastery")
    void completionTest() {
        Grid grid = new Grid(7, 7, true);
        Tile end = new Tile(TileType.RoadEnd);
        rotateUntil(end, GridDirection.EAST, TerrainType.ROAD);
        assertTrue(grid.place(2, 3, end));
        buildHole(grid);
        GridSpot foundation = grid.getFoundation();
        CastleAndRoadPattern before = new CastleAndRoadPattern(foundation, GridDirection.EAST, TerrainType.ROAD);
        before.removeTileTags();
        assertFalse(before.isComplete(), "The road is open towards the hole");

        assertTrue(grid.place(4, 3, new Tile(TileType.Abbey)));
        CastleAndRoadPattern after = new CastleAndRoadPattern(foundation, GridDirection.EAST, TerrainType.ROAD);
        after.removeTileTags();
        assertTrue(after.isComplete());
        assertEquals(2, after.getSize(), "The abbey is not a tile of the road");
        assertEquals(2, after.getPatternScore());

        MonasteryPattern monastery = new MonasteryPattern(grid.getSpot(4, 3));
        monastery.removeTileTags();
        assertEquals(8, monastery.getSize(), "The abbey and its seven neighbors");
        assertFalse(monastery.isComplete());
        assertTrue(grid.getSpot(4, 3).getTile().hasMeepleSpot(GridDirection.CENTER));
        assertFalse(grid.getSpot(4, 3).getTile().hasMeepleSpot(GridDirection.NORTH));
    }

    @Test
    @DisplayName("The mayor only stands in castles")
    void mayorTerrainTest() {
        GameSettings settings = settingsWithExpansion();
        Player player = new Player(0, settings);
        Grid grid = new Grid(3, 3, true);
        Tile foundation = grid.getFoundation().getTile(); // castle on the north, roads east and west, fields south
        assertTrue(foundation.allowsPlacingMeeple(GridDirection.NORTH, player, MeepleKind.MAYOR, settings));
        assertFalse(foundation.allowsPlacingMeeple(GridDirection.EAST, player, MeepleKind.MAYOR, settings));
        assertFalse(foundation.allowsPlacingMeeple(GridDirection.SOUTH, player, MeepleKind.MAYOR, settings));
        assertTrue(foundation.allowsPlacingMeeple(GridDirection.EAST, player, MeepleKind.STANDARD, settings));
    }

    @Test
    @DisplayName("The strength of the mayor is the number of emblems of the castle")
    void mayorStrengthTest() {
        GameSettings settings = settingsWithExpansion();
        Player first = new Player(0, settings);
        Player second = new Player(1, settings);
        Grid grid = new Grid(3, 3, true);
        FreeTile pennants = place(grid, TileType.CastleDoublePennant, TileRotation.UP, 1, 0);
        grid.getFoundation().getTile().placeMeeple(first, GridDirection.NORTH, MeepleKind.MAYOR, settings);
        pennants.force(second.getMeeple(), GridDirection.SOUTH); // the rules allow one meeple per castle, the test needs two

        CastleAndRoadPattern castle = new CastleAndRoadPattern(grid.getFoundation(), GridDirection.NORTH, TerrainType.CASTLE);
        castle.removeTileTags();
        assertEquals(2, castle.getEmblemCount());
        assertEquals(List.of(first), castle.getDominantPlayers(), "The mayor has 2 against 1");
    }

    @Test
    @DisplayName("A mayor in a castle without emblems has no strength, so a lone mayor scores nothing and an opponent wins")
    void weakMayorTest() {
        GameSettings settings = settingsWithExpansion();
        Player first = new Player(0, settings);
        Player second = new Player(1, settings);
        Grid grid = new Grid(3, 3, true);
        FreeTile wall = place(grid, TileType.CastleWall, TileRotation.UPSIDE_DOWN, 1, 0);
        grid.getFoundation().getTile().placeMeeple(first, GridDirection.NORTH, MeepleKind.MAYOR, settings);

        CastleAndRoadPattern alone = new CastleAndRoadPattern(grid.getFoundation(), GridDirection.NORTH, TerrainType.CASTLE);
        alone.removeTileTags();
        assertTrue(alone.isComplete());
        assertFalse(alone.isNotOccupied(), "The castle is occupied by the mayor");
        assertEquals(List.of(), alone.getDominantPlayers());
        alone.disburse(false);
        assertEquals(0, first.getScore());
        assertTrue(first.hasSpecialMeeple(MeepleKind.MAYOR), "A scored castle returns the mayor");

        grid.getFoundation().getTile().placeMeeple(first, GridDirection.NORTH, MeepleKind.MAYOR, settings);
        wall.force(second.getMeeple(), GridDirection.SOUTH);
        CastleAndRoadPattern shared = new CastleAndRoadPattern(grid.getFoundation(), GridDirection.NORTH, TerrainType.CASTLE);
        shared.removeTileTags();
        assertEquals(List.of(second), shared.getDominantPlayers());
    }

    @Test
    @DisplayName("The abbey is placed in a game, with a monk, and is gone afterwards")
    void gameTest() {
        TestGame game = new TestGame(false);
        Expansion.ABBEY_AND_MAYOR.addTo(game.getSettings().getTileDistribution());
        game.getSettings().setPlayerComputerControlled(false, 0);
        game.getSettings().setPlayerComputerControlled(false, 1);
        game.newRound(2, 7, 7);
        Player player = game.getRound().getPlayer(0);
        assertTrue(player.hasAbbey());
        Grid grid = game.getGrid();
        game.placeTileWithoutMeeple(TileType.Monastery, 3, 4);
        game.placeTileWithoutMeeple(TileType.Monastery, 4, 4);
        game.placeTileWithoutMeeple(TileType.CastleWall, TileRotation.UPSIDE_DOWN, 3, 2);
        game.placeTileWithoutMeeple(TileType.Monastery, 4, 2);
        game.placeTileWithoutMeeple(TileType.Monastery, 5, 2);
        game.placeTileWithoutMeeple(TileType.Monastery, 5, 3);
        assertTrue(grid.hasHole());
        assertEquals(player, game.getRound().getActivePlayer());

        game.placeAbbey(4, 3);
        game.state().placeMeeple(GridDirection.CENTER);

        assertEquals(StatePlacing.class, game.state().getClass());
        assertFalse(player.hasAbbey());
        assertNull(player.getAbbey());
        assertTrue(grid.getSpot(4, 3).getTile().isAbbey());
        assertEquals(GameSettings.MAXIMAL_MEEPLES - 1, player.getFreeMeeples(), "The monk is a standard meeple");
    }

    @Test
    @DisplayName("The record keeps the kind of the meeple")
    void recordTest() {
        GameSettings settings = settingsWithExpansion();
        GameRecord.Move abbey = new GameRecord.Move(TileType.Abbey, TileRotation.UP, 1, 2, GridDirection.CENTER, MeepleKind.STANDARD);
        GameRecord.Move mayor = new GameRecord.Move(TileType.CastleWall, TileRotation.UP, 2, 2, GridDirection.NORTH, MeepleKind.MAYOR);
        GameRecord record = GameRecord.start(settings, 2, 5L).withDecisions(List.of(abbey, mayor));
        GameRecord read = GameRecord.parse(record.toText());
        assertEquals(record, read);
        assertEquals(MeepleKind.MAYOR, ((GameRecord.Move) read.decisions().get(1)).kind());
    }

    // places tiles so that (4, 3) of a 7x7 grid is a hole: the foundation is on (3, 3), the tiles hang together
    private void buildHole(Grid grid) {
        Tile wall = new Tile(TileType.CastleWall);
        wall.rotateTo(TileRotation.UPSIDE_DOWN);
        assertTrue(grid.place(3, 2, wall));
        assertTrue(grid.place(3, 4, new Tile(TileType.Monastery)));
        assertTrue(grid.place(4, 4, new Tile(TileType.Monastery)));
        assertTrue(grid.place(4, 2, new Tile(TileType.Monastery)));
        assertTrue(grid.place(5, 2, new Tile(TileType.Monastery)));
        assertTrue(grid.place(5, 3, new Tile(TileType.Monastery)));
    }

    private void rotateUntil(Tile tile, GridDirection side, TerrainType terrain) {
        for (int i = 0; i < 4 && tile.getTerrain(side) != terrain; i++) {
            tile.rotateRight();
        }
        assertEquals(terrain, tile.getTerrain(side));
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
