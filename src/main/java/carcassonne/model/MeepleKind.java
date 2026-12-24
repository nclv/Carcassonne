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
    BARN;

    /**
     * Checks whether this is a kind that each player has once.
     * @return true for every kind but the standard meeple.
     */
    public boolean isSpecial() {
        return this != STANDARD;
    }
}
