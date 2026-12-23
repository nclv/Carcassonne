package carcassonne.testutils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import carcassonne.multiplayer.Link;
import carcassonne.multiplayer.LinkListener;

/**
 * One end of an in-memory connection for tests. Lines sent on one end arrive on the other one at once, in the calling
 * thread, and every end remembers what it sent.
 */
public final class MemoryLink implements Link {
    private final List<String> sent = Collections.synchronizedList(new ArrayList<>());
    private final List<String> early = Collections.synchronizedList(new ArrayList<>());
    private MemoryLink peer;
    private volatile LinkListener listener;
    private volatile boolean closed;
    private volatile boolean closeReported;

    private MemoryLink() {
        // use pair()
    }

    /**
     * Creates two connected ends.
     * @return the two ends.
     */
    public static MemoryLink[] pair() {
        MemoryLink first = new MemoryLink();
        MemoryLink second = new MemoryLink();
        first.peer = second;
        second.peer = first;
        return new MemoryLink[] {first, second};
    }

    @Override
    public void listen(LinkListener newListener) {
        listener = newListener;
        List<String> waiting = new ArrayList<>(early);
        early.clear();
        waiting.forEach(newListener::onLine);
        if (closed) {
            reportClose();
        }
    }

    @Override
    public void send(String line) {
        if (closed) {
            return;
        }
        sent.add(line);
        peer.receive(line);
    }

    @Override
    public void close() {
        if (closed) {
            return;
        }
        closed = true;
        reportClose();
        peer.peerClosed();
    }

    /**
     * Gives the lines this end has sent so far.
     * @return a copy of the lines.
     */
    public List<String> sent() {
        return new ArrayList<>(sent);
    }

    /**
     * Tells whether the connection has ended.
     * @return true if it is closed.
     */
    public boolean isClosed() {
        return closed;
    }

    private void receive(String line) {
        if (closed) {
            return;
        }
        if (listener == null) {
            early.add(line);
        } else {
            listener.onLine(line);
        }
    }

    private void peerClosed() {
        closed = true;
        reportClose();
    }

    private void reportClose() {
        if (listener != null && !closeReported) {
            closeReported = true;
            listener.onClose();
        }
    }
}
