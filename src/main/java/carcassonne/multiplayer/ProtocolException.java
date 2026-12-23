package carcassonne.multiplayer;

/**
 * A message that is not part of the protocol or not valid in the current state of the game.
 */
public class ProtocolException extends RuntimeException {
    private static final long serialVersionUID = -8309563162277583842L;

    /**
     * Creates the exception. The message may quote the other side, so it is made one line without markup.
     * @param message describes the problem.
     */
    public ProtocolException(String message) {
        super(Plain.line(message));
    }

    /**
     * Creates the exception.
     * @param message describes the problem.
     * @param cause is the underlying exception.
     */
    public ProtocolException(String message, Throwable cause) {
        super(Plain.line(message), cause);
    }
}
