package carcassonne.multiplayer.relay;

import java.time.Duration;
import java.util.Arrays;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import carcassonne.multiplayer.Admission;
import carcassonne.multiplayer.HostSession;
import carcassonne.multiplayer.Link;
import carcassonne.multiplayer.LinkListener;
import carcassonne.multiplayer.ProtocolException;

/**
 * The encrypted entrance of a {@link HostSession}: every connection first has to prove, in the handshake of
 * {@link SecureLink}, that it has the key of an open seat. Only then does the session get it, and the session's own
 * introduction with the token follows inside the encryption. The key of a seat and the join token of the session are
 * the same secret.
 * <p>
 * Connections that have not finished the handshake are limited in number and in time, and every failure looks the same
 * from outside. A player with an invitation code instead of a key is a visitor: after the handshake it asks to join,
 * and the host decides, see {@link Visit}.
 */
public final class SecureHost {
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(30);
    private static final Duration DECISION_TIMEOUT = Duration.ofMinutes(5);
    private static final int MAX_VISITORS = 4;

    private final HostSession session;
    private final String roomId;
    private final ScheduledExecutorService timer;
    private final Duration timeout;
    private final int maxPending;
    private final Object lock = new Object();
    private final Map<Integer, byte[]> keys = new HashMap<>(); // guarded by lock
    private final Map<String, Integer> invitations = new HashMap<>(); // guarded by lock
    private int pending; // guarded by lock
    private int visitors; // guarded by lock
    private volatile Consumer<Visit> visitListener;

    /**
     * Creates the entrance.
     * @param session is the session that gets the connections that passed the handshake.
     * @param roomId is the id of the room on the relay, which is part of every handshake.
     * @param timer closes connections whose handshake takes too long.
     * @param timeout is the time a connection has for the handshake.
     * @param maxPending is how many connections may be in the handshake at once.
     */
    public SecureHost(HostSession session, String roomId, ScheduledExecutorService timer, Duration timeout, int maxPending) {
        this.session = session;
        this.roomId = roomId;
        this.timer = timer;
        this.timeout = timeout;
        this.maxPending = maxPending;
    }

    /**
     * Opens a seat for a remote player.
     * @param seat is the number of the player of the seat.
     * @param relayHost is the host name of the relay, for the join code.
     * @return the join code for the remote player. It is a secret: give it to that player only.
     * @throws IllegalStateException if the session refuses the seat.
     */
    public JoinCode openSeat(int seat, String relayHost) {
        String token = session.openSeat(seat);
        byte[] key = Base64.getUrlDecoder().decode(token);
        synchronized (lock) {
            keys.put(seat, key);
        }
        return new JoinCode(relayHost, roomId, seat, key);
    }

    /**
     * Sets who decides about the visitors. Without it, every visitor is refused.
     * @param listener is told about a visitor, from a thread of the network.
     */
    public void setVisitListener(Consumer<Visit> listener) {
        visitListener = listener;
    }

    /**
     * Lets players with an invitation code ask to join a seat, if the host agrees. The seat has to be open.
     * @param seat is the number of the player of the seat.
     * @param code is the invitation code in its standard form.
     */
    public void addInvitation(int seat, String code) {
        synchronized (lock) {
            invitations.put(code, seat);
        }
    }

    /**
     * Closes a seat again, which disconnects its player.
     * @param seat is the number of the player of the seat.
     */
    public void closeSeat(int seat) {
        synchronized (lock) {
            byte[] key = keys.remove(seat);
            if (key != null) {
                Arrays.fill(key, (byte) 0);
            }
            invitations.values().removeIf(it -> it == seat);
        }
        session.closeSeat(seat);
    }

    /**
     * Takes over a connection from the relay.
     * @param carrier is the connection, which carries lines that nobody has checked yet.
     */
    public void accept(Link carrier) {
        boolean full;
        synchronized (lock) {
            full = pending >= maxPending;
            if (!full) {
                pending++;
            }
        }
        if (full) {
            carrier.close();
            return;
        }
        SecureLink.accept(carrier, this::keyFor, roomId, timer, timeout, new SecureLink.Acceptance() {
            @Override
            public void established(SecureLink link) {
                finished();
                if (link.isVisitor()) {
                    receiveVisitor(link);
                } else {
                    session.accept(link);
                }
            }

            @Override
            public void failed() {
                finished();
            }
        });
    }

    /**
     * Forgets all keys and closes the session.
     */
    public void close() {
        synchronized (lock) {
            keys.values().forEach(key -> Arrays.fill(key, (byte) 0));
            keys.clear();
            invitations.clear();
        }
        session.close();
    }

    private void receiveVisitor(SecureLink link) {
        synchronized (lock) {
            if (visitors >= MAX_VISITORS) {
                link.close();
                return;
            }
            visitors++;
        }
        VisitorDesk desk = new VisitorDesk(link);
        desk.expire(REQUEST_TIMEOUT);
        link.listen(desk);
    }

    private Integer seatOfInvitation(String code) {
        synchronized (lock) {
            return invitations.get(code);
        }
    }

    private String tokenOf(int seat) {
        synchronized (lock) {
            byte[] key = keys.get(seat);
            return key == null ? null : Base64.getUrlEncoder().withoutPadding().encodeToString(key);
        }
    }

    // one visitor: it may send one request, then waits for the decision of the host, and gets either the token of the seat
    // or
    // nothing. Anything else it sends ends the connection.
    private final class VisitorDesk implements LinkListener {
        private final SecureLink link;
        private boolean requested; // guarded by this
        private boolean decided; // guarded by this
        private ScheduledFuture<?> expiry; // guarded by this

        private VisitorDesk(SecureLink link) {
            this.link = link;
        }

        private synchronized void expire(Duration limit) {
            if (expiry != null) {
                expiry.cancel(false);
            }
            expiry = timer.schedule(this::refuse, limit.toMillis(), TimeUnit.MILLISECONDS);
        }

        @Override
        public synchronized void onLine(String line) {
            if (decided) {
                return;
            }
            if (requested) {
                end(); // a visitor says nothing while it waits
                return;
            }
            requested = true;
            Admission.Request request;
            try {
                request = Admission.parseRequest(line);
            } catch (ProtocolException exception) {
                end();
                return;
            }
            Integer seat = seatOfInvitation(request.code());
            Consumer<Visit> listener = visitListener;
            if (seat == null || listener == null) {
                refuse();
                return;
            }
            expire(DECISION_TIMEOUT);
            int chosen = seat;
            listener.accept(new Visit(chosen, request.name(), link.verificationWords(), () -> approve(chosen), this::refuse));
        }

        @Override
        public void onClose() {
            synchronized (this) {
                if (decided) {
                    return;
                }
            }
            end();
        }

        private synchronized void approve(int seat) {
            if (decided) {
                return;
            }
            String token = tokenOf(seat);
            if (token == null) {
                refuse();
                return;
            }
            settle();
            session.accept(link); // the session listens before the player can answer
            link.send(Admission.approved(token));
        }

        private synchronized void refuse() {
            if (decided) {
                return;
            }
            settle();
            link.send(Admission.denied());
            link.close();
        }

        private synchronized void end() {
            if (decided) {
                return;
            }
            settle();
            link.close();
        }

        // must hold the monitor of this desk
        private void settle() {
            decided = true;
            if (expiry != null) {
                expiry.cancel(false);
            }
            synchronized (lock) {
                visitors--;
            }
        }
    }

    private byte[] keyFor(int seat) {
        synchronized (lock) {
            byte[] key = keys.get(seat);
            return key == null ? null : key.clone();
        }
    }

    private void finished() {
        synchronized (lock) {
            pending--;
        }
    }
}
