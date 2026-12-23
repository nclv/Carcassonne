package carcassonne.benchmark;

import java.util.Collection;
import java.util.Comparator;
import java.util.Optional;
import java.util.Random;

import carcassonne.model.Player;
import carcassonne.model.ai.AbstractCarcassonneMove;
import carcassonne.model.ai.RuleBasedAI;
import carcassonne.model.grid.Grid;
import carcassonne.model.tile.Tile;
import carcassonne.model.tile.TileStack;
import carcassonne.settings.GameSettings;

/**
 * Experiment: the rule-based AI, but when it has to skip a turn with several tiles in hand it puts back the tile that
 * has the fewest legal placements instead of a random one. Only differs from the rule-based AI with more than one tile
 * in hand.
 */
class TileDropAI extends RuleBasedAI {
    private final GameSettings settings;
    private Grid lastGrid;
    private Player lastPlayer;

    TileDropAI(GameSettings settings, Random random) {
        super(settings, random);
        this.settings = settings;
    }

    @Override
    public Optional<AbstractCarcassonneMove> calculateBestMoveFor(Collection<Tile> tiles, Player player, Grid grid, TileStack stack) {
        lastGrid = grid;
        lastPlayer = player;
        return super.calculateBestMoveFor(tiles, player, grid, stack);
    }

    @Override
    public Tile chooseTileToDrop(Collection<Tile> tiles) {
        if (lastGrid == null || tiles.size() == 1) {
            return super.chooseTileToDrop(tiles);
        }
        return tiles.stream().min(Comparator.comparingInt(tile -> lastGrid.getPossibleMoves(tile, lastPlayer, settings).size())).orElseThrow();
    }
}
