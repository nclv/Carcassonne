package carcassonne.multiplayer.relay;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Queue;
import java.util.concurrent.CompletionStage;

import carcassonne.multiplayer.Link;
import carcassonne.multiplayer.LinkListener;

/**
 * A {@link Link} over a WebSocket of the JDK. Lines are WebSocket text messages. Nothing is read until a listener is
 * set, and the next message is only requested when the listener has returned, so a slow listener slows the sender down
 * instead of filling the memory. Sending never blocks: the lines wait in a bounded queue, and a peer that does not
 * read, which makes the queue overflow, is disconnected. Binary messages, messages that are too long and any error end
 * the connection.
 */
public final class WebSocketLink implements Link {
    /** The longest message that is accepted, a bit more than the longest encrypted line of {@link SecureLink}. */
    static final int MAX_MESSAGE = 12_000;
    private static final int MAX_QUEUED = 256;
    private static final int NORMAL_CLOSURE = 1000;
    private static final int UNSUPPORTED_DATA = 1003;
    private static final int MESSAGE_TOO_BIG = 1009;

    private final Object lock = new Object();
    private final Queue<String> queue = new ArrayDeque<>(); // guarded by lock
    private WebSocket socket; // guarded by lock
    private LinkListener listener; // guarded by lock
    private boolean sending; // guarded by lock
    private boolean closing; // guarded by lock
    private boolean ended; // guarded by lock
    private boolean closeReported; // guarded by lock
    private boolean requested; // guarded by lock
    private final StringBuilder partial = new StringBuilder(); // only the thread of the socket uses it

    private WebSocketLink() {
        // use connect()
    }

    /**
     * Starts to connect. The link is usable at once: lines that are sent before the connection is open wait, and a
     * connection that cannot be made ends the link like any other.
     * @param uri is the address, ws or wss.
     * @param bearer is a secret that goes in the Authorization header as a bearer token, or null for none.
     * @param timeout is how long the connection may take to open.
     * @return the link.
     */
    public static WebSocketLink connect(URI uri, String bearer, Duration timeout) {
        WebSocketLink link = new WebSocketLink();
        HttpClient client = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).connectTimeout(timeout).build();
        WebSocket.Builder builder = client.newWebSocketBuilder().connectTimeout(timeout).header("User-Agent", RelayApi.USER_AGENT);
        if (bearer != null) {
            builder.header("Authorization", "Bearer " + bearer);
        }
        builder.buildAsync(uri, link.new Receiver()).whenComplete((opened, error) -> {
            if (error != null) {
                link.end();
            }
        });
        return link;
    }

    @Override
    public void listen(LinkListener newListener) {
        boolean report;
        synchronized (lock) {
            listener = newListener;
            report = ended;
            requestNext();
        }
        if (report) {
            reportClose();
        }
    }

    @Override
    public void send(String line) {
        boolean overflow = false;
        synchronized (lock) {
            if (ended || closing) {
                return;
            }
            if (queue.size() >= MAX_QUEUED) {
                overflow = true;
            } else {
                queue.add(line);
                pump();
            }
        }
        if (overflow) {
            abort();
        }
    }

    @Override
    public void close() {
        synchronized (lock) {
            if (ended || closing) {
                return;
            }
            closing = true;
            pump();
        }
    }

    /**
     * Tells whether the relay has accepted the connection and it has not ended since.
     * @return true while the connection is open.
     */
    public boolean isOpen() {
        synchronized (lock) {
            return socket != null && !ended;
        }
    }

    // must hold lock: sends the next queued line, or the close message when the queue is empty
    private void pump() {
        if (socket == null || sending || ended) {
            return;
        }
        String next = queue.poll();
        if (next != null) {
            sending = true;
            socket.sendText(next, true).whenComplete((result, error) -> {
                synchronized (lock) {
                    sending = false;
                }
                if (error != null) {
                    abort();
                } else {
                    synchronized (lock) {
                        pump();
                    }
                }
            });
        } else if (closing) {
            sending = true;
            socket.sendClose(NORMAL_CLOSURE, "").whenComplete((result, error) -> {
                abort();
            });
        }
    }

    // must hold lock
    private void requestNext() {
        if (socket != null && listener != null && !requested && !ended) {
            requested = true;
            socket.request(1);
        }
    }

    private void abort() {
        WebSocket current;
        synchronized (lock) {
            current = socket;
        }
        if (current != null) {
            current.abort();
        }
        end();
    }

    private void end() {
        synchronized (lock) {
            ended = true;
            queue.clear();
        }
        reportClose();
    }

    private void reportClose() {
        LinkListener target;
        synchronized (lock) {
            if (listener == null || closeReported) {
                return;
            }
            closeReported = true;
            target = listener;
        }
        target.onClose();
    }

    private final class Receiver implements WebSocket.Listener {
        @Override
        public void onOpen(WebSocket webSocket) {
            synchronized (lock) {
                socket = webSocket;
                pump();
                requestNext();
            }
        }

        @Override
        public CompletionStage<?> onText(WebSocket webSocket, CharSequence data, boolean last) {
            partial.append(data);
            if (partial.length() > MAX_MESSAGE) {
                webSocket.sendClose(MESSAGE_TOO_BIG, "Too long").whenComplete((result, error) -> abort());
                return null;
            }
            if (last) {
                String line = partial.toString();
                partial.setLength(0);
                LinkListener target;
                synchronized (lock) {
                    target = listener;
                    requested = false;
                }
                if (target != null) {
                    target.onLine(line);
                }
                synchronized (lock) {
                    requestNext();
                }
            } else {
                webSocket.request(1);
            }
            return null;
        }

        @Override
        public CompletionStage<?> onBinary(WebSocket webSocket, java.nio.ByteBuffer data, boolean last) {
            webSocket.sendClose(UNSUPPORTED_DATA, "Text only").whenComplete((result, error) -> abort());
            return null;
        }

        @Override
        public CompletionStage<?> onClose(WebSocket webSocket, int statusCode, String reason) {
            end();
            return null;
        }

        @Override
        public void onError(WebSocket webSocket, Throwable error) {
            end();
        }
    }
}
