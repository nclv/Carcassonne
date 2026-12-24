package carcassonne.view.util;

import carcassonne.model.MeepleKind;

/**
 * The kind of meeple that a plain click on a placement spot places, which the player picks in the placement window.
 * Modifier clicks still place a specific kind. The choice is shared by the placement window and the board.
 */
public final class PieceChoice {
    private static volatile MeepleKind selected = MeepleKind.STANDARD;

    private PieceChoice() {
        // static access only
    }

    /**
     * Returns the chosen kind.
     * @return the kind a plain click places.
     */
    public static MeepleKind get() {
        return selected;
    }

    /**
     * Chooses the kind a plain click places.
     * @param kind is the kind.
     */
    public static void set(MeepleKind kind) {
        selected = kind;
    }
}
