package carcassonne.multiplayer;

/**
 * One connection that carries lines of text in both directions, for example a WebSocket through a relay. The protocol
 * does not care how the lines travel. Implementations must keep the order of the lines, deliver the calls of a
 * {@link LinkListener} one after the other, and call {@link LinkListener#onClose()} exactly once when the connection
 * ends for any reason.
 */
public interface Link {

    /**
     * Sets the listener, which receives everything that arrives from now on. Call it once, before any line is expected.
     * @param listener receives the lines and the end of the connection.
     */
    void listen(LinkListener listener);

    /**
     * Queues a line for sending. This must never block the caller: a transport whose queue is full because the other side
     * does not read must close the connection instead.
     * @param line is the line without a line break.
     */
    void send(String line);

    /**
     * Closes the connection after the lines that were queued before are sent, if the transport can. It does nothing if the
     * connection is closed already.
     */
    void close();
}
