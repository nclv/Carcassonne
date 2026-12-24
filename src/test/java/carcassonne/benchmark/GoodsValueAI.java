package carcassonne.benchmark;

import java.util.Random;

import carcassonne.model.Player;
import carcassonne.model.ai.GoodsPotential;
import carcassonne.model.ai.PatternPotential;
import carcassonne.model.ai.RuleBasedAI;
import carcassonne.model.grid.Grid;
import carcassonne.model.tile.TileStack;
import carcassonne.settings.GameSettings;

/**
 * Experiment: the rule-based AI, but a move that completes a castle gains points for its goods tokens.
 */
class GoodsValueAI extends RuleBasedAI {
    private final double pointsPerToken;

    GoodsValueAI(GameSettings settings, Random random, double pointsPerToken) {
        super(settings, random);
        this.pointsPerToken = pointsPerToken;
    }

    @Override
    protected PatternPotential potentialFor(Player player, Grid grid, TileStack stack) {
        return new GoodsPotential(pointsPerToken);
    }
}
