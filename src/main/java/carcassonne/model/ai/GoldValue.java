package carcassonne.model.ai;

import java.util.ArrayList;
import java.util.List;

import carcassonne.model.Player;
import carcassonne.model.grid.Grid;
import carcassonne.model.grid.GridDirection;
import carcassonne.model.grid.GridPattern;
import carcassonne.model.grid.GridSpot;
import carcassonne.model.terrain.TerrainType;
import carcassonne.model.tile.Tile;

/**
 * Estimates how much a gold ingot on a tile is worth to a player: the ingot goes to the owners of the road, castle or
 * monastery that is completed with the tile, so it is worth more where the player has the majority of a feature that is
 * not complete yet, and less where an opponent has it.
 */
final class GoldValue {
    private static final int OWN_MAJORITY = 4;
    private static final int OWN_SHARE = 2;
    private static final int OPPONENT = -2;

    private GoldValue() {
        // private constructor ensures non-instantiability!
    }

    /**
     * Estimates the value of a gold ingot on a tile.
     * @param tile is the placed tile that gets the ingot.
     * @param player is the player who places the ingot.
     * @param grid is the grid of the tile.
     * @return the value, higher is better.
     */
    static int of(Tile tile, Player player, Grid grid) {
        GridSpot spot = tile.getGridSpot();
        int value = 0;
        List<GridDirection> counted = new ArrayList<>(); // each feature once, even if it touches several sides of the tile
        for (GridDirection direction : GridDirection.tilePositions()) {
            TerrainType terrain = tile.getTerrain(direction);
            if ((terrain == TerrainType.CASTLE || terrain == TerrainType.ROAD || terrain == TerrainType.MONASTERY)
                    && counted.stream().noneMatch(it -> tile.hasConnection(direction, it))) {
                counted.add(direction);
                GridPattern pattern = spot.createPattern(direction); // this removes its tags from the grid again
                if (!pattern.isComplete()) {
                    value += rate(pattern, player);
                }
            }
        }
        for (GridSpot neighbor : grid.getNeighbors(spot, false, GridDirection.neighbors())) {
            if (neighbor.getTile().getTerrain(GridDirection.CENTER) == TerrainType.MONASTERY) { // its ingots include the tiles around it
                GridPattern monastery = neighbor.createPattern(GridDirection.CENTER);
                if (!monastery.isComplete()) {
                    value += rate(monastery, player);
                }
            }
        }
        return value;
    }

    private static int rate(GridPattern pattern, Player player) {
        if (pattern.isNotOccupied()) {
            return 0;
        }
        if (pattern.getDominantPlayers().contains(player)) {
            return OWN_MAJORITY;
        }
        return pattern.isOccupiedBy(player) ? OWN_SHARE : OPPONENT;
    }
}
