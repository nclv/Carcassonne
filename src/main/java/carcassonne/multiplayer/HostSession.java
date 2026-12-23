package carcassonne.multiplayer;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;

import carcassonne.control.ControllerFacade;
import carcassonne.control.MainController;
import carcassonne.control.SeatRoutingUserInterface;
import carcassonne.settings.GameSettings;

/**
 * The host side of a game with remote seats. The host opens a seat and gets a secret join token for it, tells the token
 * to one remote player, and the player's client presents it in its introduction. The session checks every connection
 * before it trusts it:
 * <ul>
 * <li>A connection has to introduce itself with a valid token within a time limit, or it is closed. Only a few
 * connections may wait for an introduction at the same time.</li>
 * <li>A token is secret, random (256 bits), compared in constant time, works for one seat and is used up when its
 * connection ends: a seat cannot be rejoined, because the client of a game that is running cannot catch up.</li>
 * <li>Every connection has a limit for the number of lines per second. Any invalid line closes the connection.</li>
 * <li>Seats can only be joined before the first round starts.</li>
 * </ul>
 * When a remote player leaves, the seat becomes local again, see {@link SessionListener#left}.
 */
public final class HostSession {
    private static final int TOKEN_BYTES = 32;
    private static final int MAX_TOKEN_LENGTH = 128;
    private static final int MAX_VERSION = 1_000;

    private final HostGame game;
    private final SeatRoutingUserInterface router;
    private final GameSettings settings;
    private final ScheduledExecutorService timer;
    private final Limits limits;
    private final LongSupplier nanoClock;
    private final SessionListener listener;
    private final SecureRandom random = new SecureRandom();

    private final Object lock = new Object();
    private final Map<Integer, OpenSeat> seats = new TreeMap<>(); // guarded by lock
    private final Set<Connection> connections = new HashSet<>(); // guarded by lock
    private int pending; // guarded by lock
    private boolean started; // guarded by lock

    /**
     * Creates the session.
     * @param game is the game of the host.
     * @param router is the user interface of the host that sends the events to the remote seats.
     * @param settings are the settings of the host.
     * @param timer runs the handshake time limits.
     * @param limits are the limits for connections.
     * @param nanoClock is the clock of the rate limits.
     * @param listener is told about joins and departures.
     */
    public HostSession(HostGame game, SeatRoutingUserInterface router, GameSettings settings, ScheduledExecutorService timer, Limits limits,
            LongSupplier nanoClock, SessionListener listener) {
        this.game = game;
        this.router = router;
        this.settings = settings;
        this.timer = timer;
        this.limits = limits;
        this.nanoClock = nanoClock;
        this.listener = listener;
    }

    /**
     * Creates a session for a game controller with the normal limits.
     * @param controller is the controller of the game of the host.
     * @param router is the user interface of the host, which the controller was connected to.
     * @param timer runs the handshake time limits.
     * @param listener is told about joins and departures.
     * @return the session.
     */
    public static HostSession forController(MainController controller, SeatRoutingUserInterface router, ScheduledExecutorService timer,
            SessionListener listener) {
        HostGame game = new HostGame() {
            @Override
            public ControllerFacade remoteSeat(int seat) {
                return controller.getRemoteSeatFacade(seat);
            }

            @Override
            public void startRound() {
                controller.getFacade().requestNewRound();
            }
        };
        return new HostSession(game, router, controller.getSettings(), timer, Limits.DEFAULT, System::nanoTime, listener);
    }

    /**
     * Opens a seat for a remote player.
     * @param seat is the number of the player of the seat. It must be a human player.
     * @return the join token for the remote player. It is a secret: give it to that player only.
     * @throws IllegalStateException if the seat is open already, is played by the computer, or the game has started.
     */
    public String openSeat(int seat) {
        if (seat < 0 || seat >= GameSettings.MAXIMAL_PLAYERS) {
            throw new IllegalArgumentException("There is no seat " + seat + ".");
        }
        if (settings.isPlayerComputerControlled(seat)) {
            throw new IllegalStateException("Seat " + seat + " is played by the computer.");
        }
        byte[] bytes = new byte[TOKEN_BYTES];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        synchronized (lock) {
            if (started) {
                throw new IllegalStateException("The game has started.");
            }
            if (seats.containsKey(seat)) {
                throw new IllegalStateException("Seat " + seat + " is open already.");
            }
            seats.put(seat, new OpenSeat(seat, token.getBytes(StandardCharsets.UTF_8)));
        }
        return token;
    }

    /**
     * Closes a seat again, which disconnects its player.
     * @param seat is the number of the player of the seat.
     */
    public void closeSeat(int seat) {
        Connection connection;
        synchronized (lock) {
            OpenSeat open = seats.remove(seat);
            connection = open == null ? null : open.connection;
        }
        if (connection != null) {
            connection.close("The host closed the seat.");
        }
    }

    /**
     * Tells whether every open seat has a player.
     * @return true if no open seat is waiting for its player.
     */
    public boolean isReady() {
        synchronized (lock) {
            return seats.values().stream().allMatch(it -> it.connection != null);
        }
    }

    /**
     * Starts the first round. From then on, nobody can join.
     * @throws IllegalStateException if an open seat has no player yet.
     */
    public void startGame() {
        synchronized (lock) {
            for (OpenSeat open : seats.values()) {
                if (open.connection == null) {
                    throw new IllegalStateException("Seat " + open.number + " has no player yet.");
                }
            }
            started = true;
        }
        game.startRound();
    }

    /**
     * Takes over a new connection, which has to introduce itself before anything else happens.
     * @param link is the connection.
     */
    public void accept(Link link) {
        Connection connection = new Connection(link);
        synchronized (lock) {
            if (pending >= limits.maxPendingLinks()) {
                connection = null;
            } else {
                pending++;
                connections.add(connection);
            }
        }
        if (connection == null) {
            link.close();
            return;
        }
        Connection accepted = connection;
        synchronized (lock) {
            accepted.timeout = timer.schedule(() -> accepted.closeIfPending("No introduction in time."), limits.handshakeTimeout().toMillis(),
                    TimeUnit.MILLISECONDS);
        }
        link.listen(accepted);
    }

    /**
     * Closes every connection and every seat.
     */
    public void close() {
        List<Connection> open;
        synchronized (lock) {
            open = new ArrayList<>(connections);
            seats.clear();
        }
        open.forEach(it -> it.close("The host closed the session."));
    }

    private static final class OpenSeat {
        private final int number;
        private final byte[] token;
        private Connection connection;

        private OpenSeat(int number, byte[] token) {
            this.number = number;
            this.token = token;
        }
    }

    private enum State {
        PENDING,
        ACTIVE,
        CLOSED
    }

    private final class Connection implements LinkListener {
        private final Link link;
        private final RateLimiter rateLimiter;
        private ScheduledFuture<?> timeout; // guarded by lock
        private State state = State.PENDING; // guarded by lock
        private int seat = -1; // guarded by lock
        private RequestDecoder requests; // guarded by lock, set before the state becomes ACTIVE

        private Connection(Link link) {
            this.link = link;
            rateLimiter = new RateLimiter(limits.burstLines(), limits.linesPerSecond(), nanoClock);
        }

        @Override
        public void onLine(String line) {
            if (!rateLimiter.tryAcquire()) {
                close("Too many lines.");
                return;
            }
            State current;
            RequestDecoder decoder;
            synchronized (lock) {
                current = state;
                decoder = requests;
            }
            try {
                if (current == State.PENDING) {
                    introduce(line);
                } else if (current == State.ACTIVE) {
                    decoder.accept(line);
                }
            } catch (ProtocolException exception) {
                close("Protocol error: " + exception.getMessage());
            }
        }

        @Override
        public void onClose() {
            close("The connection ended.");
        }

        private void introduce(String line) {
            Fields fields = new Fields(line);
            if (!Commands.HELLO.equals(fields.command())) {
                throw new ProtocolException("The first line must be an introduction.");
            }
            int version = fields.integer(0, MAX_VERSION);
            byte[] token = fields.text(1, MAX_TOKEN_LENGTH).getBytes(StandardCharsets.UTF_8);
            fields.finish();
            if (version != Commands.PROTOCOL_VERSION) {
                reject(Commands.REJECT_VERSION);
                return;
            }
            int joined = -1;
            synchronized (lock) {
                OpenSeat match = null;
                for (OpenSeat open : seats.values()) { // compares with every seat, so the time does not tell which one matches
                    boolean same = MessageDigest.isEqual(open.token, token);
                    if (same && open.connection == null && match == null && !started) {
                        match = open;
                    }
                }
                if (match != null && state == State.PENDING) {
                    match.connection = this;
                    state = State.ACTIVE;
                    seat = match.number;
                    pending--;
                    if (timeout != null) {
                        timeout.cancel(false);
                    }
                    requests = new RequestDecoder(game.remoteSeat(seat));
                    link.send(Wire.join(List.of(Commands.WELCOME, seat)));
                    router.attachRemote(seat, new EventEncoder(link::send, settings));
                    joined = seat;
                }
            }
            if (joined < 0) {
                reject(Commands.REJECT_DENIED);
            } else {
                listener.joined(joined);
            }
        }

        private void reject(String reason) {
            link.send(Wire.join(List.of(Commands.REJECT, reason)));
            close("Rejected: " + reason);
        }

        private void closeIfPending(String reason) {
            boolean waiting;
            synchronized (lock) {
                waiting = state == State.PENDING;
            }
            if (waiting) {
                close(reason);
            }
        }

        private void close(String reason) {
            int left = -1;
            synchronized (lock) {
                if (state == State.CLOSED) {
                    return;
                }
                if (state == State.PENDING) {
                    pending--;
                } else {
                    left = seat;
                    OpenSeat open = seats.get(seat);
                    if (open != null && open.connection == this) {
                        seats.remove(seat); // the token is used up
                    }
                    router.detachRemote(seat);
                }
                state = State.CLOSED;
                connections.remove(this);
                if (timeout != null) {
                    timeout.cancel(false);
                }
            }
            link.close();
            if (left >= 0) {
                listener.left(left, reason);
            }
        }
    }
}
