package carcassonne.benchmark;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Random;

import carcassonne.model.Player;
import carcassonne.model.ai.AbstractCarcassonneMove;
import carcassonne.model.ai.ArtificialIntelligence;
import carcassonne.model.grid.Grid;
import carcassonne.model.tile.Tile;
import carcassonne.model.tile.TileStack;
import carcassonne.settings.GameSettings;

/**
 * Baseline that always plays the move with the highest immediate zero-sum value and ignores every meeple heuristic of
 * the rule-based AI. Equal moves are chosen at random.
 */
class GreedyAI implements ArtificialIntelligence {
    private final GameSettings settings;
    private final Random random;
    private Optional<AbstractCarcassonneMove> currentMove = Optional.empty();

    GreedyAI(GameSettings settings, Random random) {
        this.settings = settings;
        this.random = random;
    }

    @Override
    public Optional<AbstractCarcassonneMove> getCurrentMove() {
        return currentMove;
    }

    @Override
    public Optional<AbstractCarcassonneMove> calculateBestMoveFor(Collection<Tile> tiles, Player player, Grid grid, TileStack stack) {
        double best = Double.NEGATIVE_INFINITY;
        List<AbstractCarcassonneMove> bestMoves = new ArrayList<>();
        for (Tile tile : tiles) {
            for (AbstractCarcassonneMove move : grid.getPossibleMoves(tile, player, settings)) {
                if (move.getValue() > best) {
                    best = move.getValue();
                    bestMoves.clear();
                }
                if (move.getValue() == best) {
                    bestMoves.add(move);
                }
            }
        }
        currentMove = bestMoves.isEmpty() ? Optional.empty() : Optional.of(bestMoves.get(random.nextInt(bestMoves.size())));
        return currentMove;
    }

    @Override
    public Tile chooseTileToDrop(Collection<Tile> tiles) {
        return tiles.stream().skip(random.nextInt(tiles.size())).findFirst().orElseThrow();
    }
}
