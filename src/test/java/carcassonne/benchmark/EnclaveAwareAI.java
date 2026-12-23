package carcassonne.benchmark;

import java.util.Comparator;
import java.util.Random;

import carcassonne.model.ai.AbstractCarcassonneMove;
import carcassonne.model.ai.RuleBasedAI;
import carcassonne.model.grid.Grid;
import carcassonne.model.grid.GridDirection;
import carcassonne.model.grid.GridSpot;
import carcassonne.settings.GameSettings;

/**
 * Experiment: the rule-based AI, but among moves with equal value it first prefers the move that closes off the fewest
 * free regions of the grid (upstream issue 6), and only then applies the usual rules.
 */
class EnclaveAwareAI extends RuleBasedAI {

    EnclaveAwareAI(GameSettings settings, Random random) {
        super(settings, random);
    }

    @Override
    protected Comparator<AbstractCarcassonneMove> tieBreaker(Grid grid) {
        return Comparator.comparingInt((AbstractCarcassonneMove move) -> -closedOffDirections(grid, move)).thenComparing(super.tieBreaker(grid));
    }

    private static int closedOffDirections(Grid grid, AbstractCarcassonneMove move) {
        GridSpot spot = grid.getSpot(move.getX(), move.getY());
        int closed = 0;
        for (GridDirection direction : GridDirection.directNeighbors()) {
            if (grid.isClosingFreeSpotsOff(spot, direction)) {
                closed++;
            }
        }
        return closed;
    }
}
