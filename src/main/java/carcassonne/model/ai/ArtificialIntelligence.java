package carcassonne.model.ai;

import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

import carcassonne.model.Player;
import carcassonne.model.grid.Grid;
import carcassonne.model.grid.WagonTarget;
import carcassonne.model.tile.Tile;
import carcassonne.model.tile.TileStack;

public interface ArtificialIntelligence {
    /**
     * @return returns the last calculated best move without recomputing it.
     */
    Optional<AbstractCarcassonneMove> getCurrentMove();

    /**
     * Calculates a new best move for a player who places a tile on a grid. This move can be retrieved without recomputing
     * it with {@link ArtificialIntelligence#getCurrentMove()}
     * @param tiles is the set of tiles to choose from.
     * @param player is the player who places the tile.
     * @param grid is the grid on which the tile should be placed.
     */
    Optional<AbstractCarcassonneMove> calculateBestMoveFor(Collection<Tile> tiles, Player player, Grid grid, TileStack stack);

    /**
     * Determines which tile to drop when the AI is skipping a turn.
     * @param tiles is a list of tiles to drop.
     * @return the best tile to drop.
     */
    Tile chooseTileToDrop(Collection<Tile> tiles);

    /**
     * Chooses where a wagon moves after the feature it stood on was scored. The default moves it to the feature that is
     * worth the most points at the moment.
     * @param player is the owner of the wagon.
     * @param grid is the grid.
     * @param targets are the features the wagon can move to, which are not empty.
     * @return the chosen target, or empty to leave the wagon with its owner.
     */
    default Optional<WagonTarget> chooseWagonTarget(Player player, Grid grid, List<WagonTarget> targets) {
        return targets.stream().max(Comparator.comparingInt(it -> grid.getSpot(it.x(), it.y()).createPattern(it.position()).getPatternScore()));
    }

    /**
     * Chooses the tile that gets the second gold ingot after a tile with a gold symbol was placed. The default prefers a
     * tile whose roads, castles or monastery the player occupies and that are not complete yet, because the player collects
     * the ingots when such a feature is completed with the majority, and avoids the features of other players.
     * @param player is the player who places the ingot.
     * @param grid is the grid.
     * @param candidates are the tiles next to the placed tile, at least one.
     * @return the chosen tile.
     */
    default Tile chooseGoldTile(Player player, Grid grid, List<Tile> candidates) {
        return candidates.stream().max(Comparator.comparingInt(it -> GoldValue.of(it, player, grid))).orElseThrow();
    }

}
