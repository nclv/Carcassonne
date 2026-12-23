package carcassonne.multiplayer;

import java.time.Duration;

/**
 * The limits that protect a host from connections that misbehave.
 * @param maxPendingLinks is the number of connections that may be waiting to introduce themselves at the same time.
 * More are closed at once.
 * @param handshakeTimeout is how long a connection has to send a valid introduction before it is closed.
 * @param burstLines is the number of lines a connection may send at once.
 * @param linesPerSecond is the number of lines per second a connection may send for longer. A game needs a few per
 * second at most.
 */
public record Limits(int maxPendingLinks, Duration handshakeTimeout, int burstLines, int linesPerSecond) {

    /** The limits for normal use. */
    public static final Limits DEFAULT = new Limits(8, Duration.ofSeconds(10), 30, 10);

    /** The length of the longest line of the protocol, which every {@link Link} has to carry. */
    public static final int MAX_LINE_LENGTH = Wire.MAX_LINE_LENGTH;

    /**
     * Checks the values.
     */
    public Limits {
        if (maxPendingLinks < 1 || burstLines < 1 || linesPerSecond < 1 || handshakeTimeout.isNegative() || handshakeTimeout.isZero()) {
            throw new IllegalArgumentException("All limits must be positive.");
        }
    }
}
