package carcassonne.model;

/**
 * The kinds of meeples. Players have seven standard meeples. The other kinds belong to expansions and each player has
 * one of them.
 */
public enum MeepleKind {
    /** The meeple of the base game. */
    STANDARD,
    /** The large meeple of Inns and Cathedrals, which counts as two standard meeples. */
    LARGE,
    /**
     * The mayor of Abbey and Mayor, which only stands in castles and is as strong as the castle has emblems. It does not
     * share the castle with another knight.
     */
    MAYOR,
    /** The wagon of Abbey and Mayor, which counts as a standard meeple but moves on after it scored. */
    WAGON,
    /**
     * The barn of Abbey and Mayor, which stands on a corner where four tiles meet in a field. It scores the field when it
     * is placed and when the field joins another one, and at the end of the game, and stays until then.
     */
    BARN,
    /**
     * The builder of Traders and Builders. It stands next to a knight or traveler on a castle or road and grants a second
     * turn when a later tile continues that feature. It has no strength and never stands alone.
     */
    BUILDER,
    /**
     * The pig of Traders and Builders. It stands next to a farmer and scores 3 points per completed castle that touches the
     * field when a castle with an emblem is completed. It has no strength and never stands alone.
     */
    PIG;

    /**
     * Checks whether this is a kind that is placed next to a meeple instead of on a feature of its own.
     * @return true for the builder and the pig.
     */
    public boolean isCompanion() {
        return this == BUILDER || this == PIG;
    }

    /**
     * Checks whether this is a kind that each player has once.
     * @return true for every kind but the standard meeple.
     */
    public boolean isSpecial() {
        return this != STANDARD;
    }
}
