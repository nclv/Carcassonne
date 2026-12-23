package carcassonne.multiplayer.crypto;

/**
 * A failed handshake or a message that does not decrypt. The text never contains key material or plaintext.
 */
public final class NoiseException extends Exception {
    private static final long serialVersionUID = 1L;

    /**
     * Creates the exception.
     * @param message says what failed, in general terms.
     */
    public NoiseException(String message) {
        super(message);
    }

    /**
     * Creates the exception.
     * @param message says what failed, in general terms.
     * @param cause is the exception of the platform.
     */
    public NoiseException(String message, Throwable cause) {
        super(message, cause);
    }
}
