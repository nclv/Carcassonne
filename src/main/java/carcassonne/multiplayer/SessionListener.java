package carcassonne.multiplayer;

/**
 * Tells the user interface of the host what happens to the remote seats. The calls come from the threads of the
 * transport, so an implementation has to move the work to its own thread.
 */
public interface SessionListener {
    /** A listener that ignores everything. */
    SessionListener NONE = new SessionListener() {
        // nothing to do
    };

    /**
     * A remote player joined a seat.
     * @param seat is the number of the player of the seat.
     */
    default void joined(int seat) {
        // ignored by default
    }

    /**
     * A remote player left a seat or lost the connection. The seat is local again: the host decides what happens in its
     * turn, because a remote player cannot come back to a game that is running.
     * @param seat is the number of the player of the seat.
     * @param reason says why in a few words, for the host.
     */
    default void left(int seat, String reason) {
        // ignored by default
    }
}
