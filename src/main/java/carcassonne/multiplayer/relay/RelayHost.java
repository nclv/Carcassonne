package carcassonne.multiplayer.relay;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

import carcassonne.multiplayer.Link;
import carcassonne.multiplayer.LinkListener;

/**
 * The host's end of the relay. The host has one connection to the relay for the whole room, and the relay tells the
 * guests apart with an id, see {@code relay/src/room-core.js}. This class turns that one connection into one
 * {@link Link} per guest:
 * <ul>
 * <li>{@code + <id>}: a guest connected, which becomes a new link for the acceptor.</li>
 * <li>{@code - <id>}: that guest left.</li>
 * <li>{@code c <id> <line>}: a line from that guest.</li>
 * <li>{@code x <id>}: sent by the host to close one guest. Lines to a guest go as {@code c <id> <line>}.</li>
 * </ul>
 * The relay is trusted to route but not to keep secrets: the lines are encrypted by {@link SecureLink} above this
 * class. A line from the relay that does not follow the format ends everything.
 */
public final class RelayHost implements LinkListener {
    static final int MAX_GUESTS = 4;

    private final Link relay;
    private final Consumer<Link> acceptor;
    private final Runnable relayClosed;
    private final Object lock = new Object();
    private final Map<Integer, Guest> guests = new HashMap<>(); // guarded by lock

    /**
     * Creates the end.
     * @param relay is the connection of the host to the relay.
     * @param acceptor gets every guest that connects, as its own link.
     */
    public RelayHost(Link relay, Consumer<Link> acceptor) {
        this(relay, acceptor, () -> {
        });
    }

    /**
     * Creates the end.
     * @param relay is the connection of the host to the relay.
     * @param acceptor gets every guest that connects, as its own link.
     * @param relayClosed is called once the connection to the relay has ended and every guest was told.
     */
    public RelayHost(Link relay, Consumer<Link> acceptor, Runnable relayClosed) {
        this.relay = relay;
        this.acceptor = acceptor;
        this.relayClosed = relayClosed;
    }

    /**
     * Starts to listen to the relay.
     */
    public void start() {
        relay.listen(this);
    }

    /**
     * Closes the connection to the relay and with it every guest.
     */
    public void close() {
        relay.close();
    }

    @Override
    public void onLine(String line) {
        String[] parts = line.split(" ", 3);
        if (parts.length < 2 || !parts[1].matches("[1-9]")) {
            fail();
            return;
        }
        int id = Integer.parseInt(parts[1]);
        if (id > MAX_GUESTS) {
            fail();
            return;
        }
        switch (parts[0]) {
            case "+" -> joined(id, parts.length == 2);
            case "-" -> left(id, parts.length == 2);
            case "c" -> received(id, parts.length == 3 ? parts[2] : null);
            default -> fail();
        }
    }

    @Override
    public void onClose() {
        List<Guest> all;
        synchronized (lock) {
            all = new ArrayList<>(guests.values());
            guests.clear();
        }
        all.forEach(Guest::reportClose);
        relayClosed.run();
    }

    private void joined(int id, boolean valid) {
        Guest guest = new Guest(id);
        boolean known;
        synchronized (lock) {
            known = guests.containsKey(id);
            if (!known && valid) {
                guests.put(id, guest);
            }
        }
        if (known || !valid) {
            fail();
        } else {
            acceptor.accept(guest);
        }
    }

    private void left(int id, boolean valid) {
        Guest guest;
        synchronized (lock) {
            guest = guests.remove(id);
        }
        if (!valid) {
            fail();
        } else if (guest != null) {
            guest.reportClose();
        }
    }

    private void received(int id, String text) {
        Guest guest;
        synchronized (lock) {
            guest = guests.get(id);
        }
        if (text == null || text.isEmpty()) {
            fail();
        } else if (guest != null) {
            guest.deliver(text);
        }
    }

    private void fail() {
        relay.close();
    }

    private final class Guest implements Link {
        private final int id;
        private final AtomicBoolean closed = new AtomicBoolean();
        private final List<String> early = new ArrayList<>(); // guarded by this
        private LinkListener listener; // guarded by this
        private boolean closeReported; // guarded by this

        private Guest(int id) {
            this.id = id;
        }

        @Override
        public void listen(LinkListener newListener) {
            List<String> waiting;
            boolean ended;
            synchronized (this) {
                listener = newListener;
                waiting = new ArrayList<>(early);
                early.clear();
                ended = closed.get();
            }
            waiting.forEach(newListener::onLine);
            if (ended) {
                reportClose();
            }
        }

        @Override
        public void send(String line) {
            if (!closed.get()) {
                relay.send("c " + id + " " + line);
            }
        }

        @Override
        public void close() {
            if (closed.compareAndSet(false, true)) {
                synchronized (lock) {
                    guests.remove(id, this);
                }
                relay.send("x " + id);
                reportClose();
            }
        }

        private void deliver(String text) {
            LinkListener target;
            synchronized (this) {
                target = listener;
                if (target == null) {
                    early.add(text);
                    return;
                }
            }
            if (!closed.get()) {
                target.onLine(text);
            }
        }

        private void reportClose() {
            LinkListener target;
            synchronized (this) {
                closed.set(true);
                if (listener == null || closeReported) {
                    return;
                }
                closeReported = true;
                target = listener;
            }
            target.onClose();
        }
    }
}
