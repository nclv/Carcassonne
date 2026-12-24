package carcassonne.benchmark;

import java.util.Random;

import carcassonne.model.Player;
import carcassonne.model.ai.AbstractCarcassonneMove;
import carcassonne.model.ai.RuleBasedAI;
import carcassonne.model.terrain.TerrainType;
import carcassonne.model.tile.TileStack;
import carcassonne.settings.GameSettings;

/**
 * Experiment: the rule-based AI, but it places the large meeple of Inns and Cathedrals by a policy. It only differs
 * from the rule-based AI in games with that expansion.
 */
class LargeMeepleAI extends RuleBasedAI {

    /** When the large meeple is placed. */
    enum Policy {
        /** Never, as the rule-based AI did before it used the large meeple. */
        NEVER,
        /** On every feature but fields, as soon as the move places a meeple. */
        FEATURES,
        /** On features and fields when the move already scores at least a few points. */
        VALUABLE
    }

    private static final double VALUABLE_MOVE = 4;
    private final Policy policy;

    LargeMeepleAI(GameSettings settings, Random random, Policy policy) {
        super(settings, random);
        this.policy = policy;
    }

    @Override
    protected boolean useLargeMeeple(AbstractCarcassonneMove move, Player player, TileStack stack) {
        boolean onFields = move.getMeepleType() == TerrainType.FIELDS;
        return switch (policy) {
            case NEVER -> false;
            case FEATURES -> !onFields;
            case VALUABLE -> move.getValue() >= VALUABLE_MOVE;
        };
    }
}
