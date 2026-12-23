package carcassonne.multiplayer;

/**
 * Receives what arrives on a {@link Link}.
 */
public interface LinkListener {

    /**
     * Called for every line that arrives. The line is not trusted: it may be of any length and content.
     * @param line is the line without a line break.
     */
    void onLine(String line);

    /**
     * Called once when the connection has ended.
     */
    void onClose();
}
