package carcassonne.benchmark;

import java.util.Random;

import carcassonne.model.Player;
import carcassonne.model.ai.CompletionOdds;
import carcassonne.model.ai.PatternPotential;
import carcassonne.model.ai.RuleBasedAI;
import carcassonne.model.grid.Grid;
import carcassonne.model.tile.TileStack;
import carcassonne.settings.GameSettings;

/**
 * Experiment: the rule-based AI, but a move is also worth the change of what the unfinished patterns it touches are
 * expected to score, from the chance that the remaining tiles complete them.
 */
class OddsAI extends RuleBasedAI {
    private final GameSettings settings;

    OddsAI(GameSettings settings, Random random) {
        super(settings, random);
        this.settings = settings;
    }

    @Override
    protected PatternPotential potentialFor(Player player, Grid grid, TileStack stack) {
        return new CompletionOdds(stack, settings.getNumberOfPlayers());
    }
}
