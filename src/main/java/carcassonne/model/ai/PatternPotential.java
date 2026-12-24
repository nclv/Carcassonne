package carcassonne.model.ai;

import java.util.Collection;

import carcassonne.model.Player;
import carcassonne.model.grid.GridPattern;

/**
 * Estimates the points that unfinished patterns are expected to score in the future, on top of what they score now. A
 * move is valued by how much it changes this estimate for the patterns it touches.
 */
@FunctionalInterface
public interface PatternPotential {
    /** Estimates nothing, which values a move only by what its patterns score now. */
    PatternPotential NONE = (_, _) -> 0;

    /**
     * Estimates the future points of patterns, seen as a zero-sum game like the score of a move.
     * @param patterns are the patterns, built with the tiles that are on the grid at the moment.
     * @param actingPlayer is the player whose gain counts positive.
     * @return the expected points the acting player gains minus those that the other dominant players gain.
     */
    double of(Collection<GridPattern> patterns, Player actingPlayer);
}
