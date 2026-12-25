package carcassonne.view.util;

/**
 * What the next click on a tile of the grid does in a game with towers: the player picks an action in the placement
 * window, and the click on the tower then builds a floor on it or puts a meeple on it. Like {@link PieceChoice}, the
 * choice is shared by the placement window and the board, and it lasts for one click.
 */
public final class TowerChoice {
    /** The action of the next click. */
    public enum Action {
        /** A click places a tile, as usual. */
        NONE,
        /** A click on a tower builds a floor on it. */
        FLOOR,
        /** A click on a tower puts a meeple on it. */
        MEEPLE
    }

    private static volatile Action selected = Action.NONE;

    private TowerChoice() {
        // static access only
    }

    /**
     * Returns the action of the next click.
     * @return the action.
     */
    public static Action get() {
        return selected;
    }

    /**
     * Chooses the action of the next click.
     * @param action is the action.
     */
    public static void set(Action action) {
        selected = action;
    }
}
