package carcassonne.benchmark;

import java.util.Random;

import carcassonne.model.MeepleKind;
import carcassonne.model.Player;
import carcassonne.model.ai.AbstractCarcassonneMove;
import carcassonne.model.ai.RuleBasedAI;
import carcassonne.settings.GameSettings;

/**
 * Experiment: the rule-based AI, but the builder and the pig go next to a meeple only as the policy says.
 */
class CompanionAI extends RuleBasedAI {

    enum Policy {
        NONE,
        BUILDER,
        PIG
    }

    private final Policy policy;

    CompanionAI(GameSettings settings, Random random, Policy policy) {
        super(settings, random);
        this.policy = policy;
    }

    @Override
    protected MeepleKind chooseCompanion(AbstractCarcassonneMove move, Player player) {
        MeepleKind companion = super.chooseCompanion(move, player);
        boolean wanted = companion == MeepleKind.BUILDER && policy == Policy.BUILDER || companion == MeepleKind.PIG && policy == Policy.PIG;
        return wanted ? companion : null;
    }
}
