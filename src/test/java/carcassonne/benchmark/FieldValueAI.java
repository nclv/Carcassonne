package carcassonne.benchmark;

import java.util.Random;

import carcassonne.model.ai.Difficulty;
import carcassonne.model.ai.RuleBasedAI;
import carcassonne.settings.GameSettings;

/**
 * Experiment: the rule-based AI, but the value a field move needs early in the game is a parameter.
 */
class FieldValueAI extends RuleBasedAI {
    private final double requiredValue;

    FieldValueAI(GameSettings settings, Random random, double requiredValue) {
        super(settings, random);
        this.requiredValue = requiredValue;
    }

    @Override
    protected double requiredFieldValue(Difficulty difficulty) {
        return requiredValue;
    }
}
