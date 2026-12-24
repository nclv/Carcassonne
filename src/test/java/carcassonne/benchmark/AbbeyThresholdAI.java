package carcassonne.benchmark;

import java.util.Random;

import carcassonne.model.ai.RuleBasedAI;
import carcassonne.settings.GameSettings;

/**
 * Experiment: the rule-based AI, but the value a move with the abbey of Abbey and Mayor needs is a parameter. It only
 * differs from the rule-based AI in games with that expansion.
 */
class AbbeyThresholdAI extends RuleBasedAI {
    private final double threshold;

    AbbeyThresholdAI(GameSettings settings, Random random, double threshold) {
        super(settings, random);
        this.threshold = threshold;
    }

    @Override
    protected double abbeyThreshold() {
        return threshold;
    }
}
