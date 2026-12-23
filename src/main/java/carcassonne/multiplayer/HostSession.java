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
import java.util.function.BooleanSupplier;
import java.util.function.LongSupplier;

import carcassonne.control.ControllerFacade;
import carcassonne.control.GameUserInterface;
import carcassonne.control.MainController;
import carcassonne.control.SeatRoutingUserInterface;
import carcassonne.settings.GameSettings;
import carcassonne.util.Messages;

/**
 * The host side of a game with remote seats. The host opens a seat and gets a secret join token for it, tells the token
 * to one remote player, and the player's client presents it in its introduction. The session checks every connection
 * before it trusts it:
 * <ul>
 * <li>A connection has to introduce itself with a valid token within a time limit, or it is closed. Only a few
 * connections may wait for an introduction at the same time.</li>
 * <li>A token is secret, random (256 bits), compared in constant time and works for one seat. Before the game starts it
 * is used up when its connection ends. In a game that is running it stays valid, so that the player can come back, see
 * below.</li>
 * <li>Every connection has a limit for the number of lines per second. Any invalid line closes the connection.</li>
 * <li>New seats can only be joined before the first round starts.</li>
 * <li>Players can chat: the host decides who the sender is, cleans every text, and limits how fast a player can
 * write.</li>
 * </ul>
 * When a remote player leaves before the game starts, the seat can be opened again. When a player leaves a game that is
 * running, the game goes on without a pause and the computer plays the seat, see {@link HostGame#seatLeft}. The player
 * can come back with the same token: the host reports the situation of the game in a few lines, and the player plays
 * again from the next turn on, see {@link HostGame#seatReturned}. A connection that shows the token of a seat which
 * still has a connection replaces it, because the old one may be dead without the host having noticed yet.
 */
public final class HostSession {
    private static final int TOKEN_BYTES = 32;
    private static final int MAX_TOKEN_LENGTH = 128;
    private static final int MAX_VERSION = 1_000;
    private static final int CHAT_BURST = 5;
    private static final int CHAT_PER_SECOND = 1;
    private static final int BATCH_MAX_LINES = Wire.MAX_TOKENS - 1;
    private static final int BATCH_MAX_CHARS = 7_000;
    private static final int BATCH_MAX_TOKEN = 3_000;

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
    private boolean closing; // guarded by lock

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

            @Override
            public void seatLeft(int seat) {
                controller.takeOverSeat(seat);
            }

            @Override
            public void seatReturned(int seat, GameUserInterface snapshot, BooleanSupplier attach) {
                controller.returnSeat(seat, snapshot, attach);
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
     * Closes every connection and every seat. The game does not continue for the players that are disconnected like this:
     * the computer does not take over, because the host ends the game with them.
     */
    public void close() {
        List<Connection> open;
        synchronized (lock) {
            closing = true;
            open = new ArrayList<>(connections);
            seats.clear();
        }
        open.forEach(it -> it.close("The host closed the session."));
    }

    /**
     * Writes a message in the chat of the game as the host.
     * @param text is the text, which is cleaned and cut.
     */
    public void say(String text) {
        Chat.clean(text).ifPresent(it -> broadcastChat(Chat.HOST, it));
    }

    private void broadcastChat(int sender, String text) {
        List<Object> tokens = new ArrayList<>(List.of(Commands.CHAT_MESSAGE, sender, text));
        if (sender != Chat.GAME) {
            tokens.add(settings.getPlayerName(sender == Chat.HOST ? 0 : sender)); // the game only tells the names when it starts
        }
        String line = Wire.join(tokens);
        List<Connection> active;
        synchronized (lock) {
            active = connections.stream().filter(it -> it.state == State.ACTIVE).toList();
        }
        active.forEach(it -> it.link.send(line));
        listener.chat(sender, text);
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
        private final RateLimiter chatLimiter;
        private ScheduledFuture<?> timeout; // guarded by lock
        private State state = State.PENDING; // guarded by lock
        private int seat = -1; // guarded by lock
        private RequestDecoder requests; // guarded by lock, set before the state becomes ACTIVE

        private Connection(Link link) {
            this.link = link;
            rateLimiter = new RateLimiter(limits.burstLines(), limits.linesPerSecond(), nanoClock);
            chatLimiter = new RateLimiter(CHAT_BURST, CHAT_PER_SECOND, nanoClock);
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
                    if (line.startsWith(Commands.CHAT + " ")) {
                        chat(line);
                    } else {
                        decoder.accept(line);
                    }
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
            boolean returning = false;
            Connection replaced = occupantOf(token);
            if (replaced != null && replaced != this) {
                replaced.close("The player connected again."); // the computer takes the seat first, and is told to hand it back below
            }
            synchronized (lock) {
                OpenSeat match = null;
                for (OpenSeat open : seats.values()) { // compares with every seat, so the time does not tell which one matches
                    boolean same = MessageDigest.isEqual(open.token, token);
                    if (same && open.connection == null && match == null) {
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
                    returning = started;
                    if (!returning) {
                        router.attachRemote(seat, new EventEncoder(link::send, settings));
                    }
                    joined = seat;
                }
            }
            if (joined < 0) {
                reject(Commands.REJECT_DENIED);
            } else {
                listener.joined(joined);
                if (returning) {
                    comeBack(joined);
                }
            }
        }

        // the connection of the seat that is open for this token and active, in a game that is running
        private Connection occupantOf(byte[] token) {
            synchronized (lock) {
                if (!started) {
                    return null;
                }
                for (OpenSeat open : seats.values()) {
                    if (MessageDigest.isEqual(open.token, token) && open.connection != null) {
                        return open.connection;
                    }
                }
                return null;
            }
        }

        // brings the player up to date and connects the live events, with no event of the game in between
        private void comeBack(int returned) {
            List<String> report = new ArrayList<>();
            EventEncoder live = new EventEncoder(link::send, settings);
            game.seatReturned(returned, new EventEncoder(report::add, settings), () -> {
                synchronized (lock) {
                    OpenSeat open = seats.get(returned);
                    if (state != State.ACTIVE || open == null || open.connection != this) {
                        return false; // the player is gone again, and the computer keeps the seat
                    }
                    sendInBatches(report);
                    router.attachRemote(returned, live);
                    return true;
                }
            });
            broadcastChat(Chat.GAME, Messages.format("net.chat.back", settings.getPlayerName(returned)));
        }

        private void sendInBatches(List<String> lines) {
            List<String> group = new ArrayList<>();
            int size = 0;
            for (String line : lines) {
                int length = Wire.encode(line).length() + 1;
                if (length > BATCH_MAX_TOKEN) {
                    sendBatch(group);
                    group = new ArrayList<>();
                    size = 0;
                    link.send(line); // too long to be inside another line
                    continue;
                }
                if (group.size() == BATCH_MAX_LINES || size + length > BATCH_MAX_CHARS) {
                    sendBatch(group);
                    group = new ArrayList<>();
                    size = 0;
                }
                group.add(line);
                size += length;
            }
            sendBatch(group);
        }

        private void sendBatch(List<String> group) {
            if (group.size() == 1) {
                link.send(group.getFirst());
            } else if (!group.isEmpty()) {
                List<String> tokens = new ArrayList<>();
                tokens.add(Commands.BATCH);
                tokens.addAll(group);
                link.send(Wire.join(tokens));
            }
        }

        private void chat(String line) {
            Fields fields = new Fields(line);
            fields.command();
            String text = fields.text(1, Chat.MAX_RAW_LENGTH);
            fields.finish();
            int sender;
            synchronized (lock) {
                sender = seat;
            }
            if (chatLimiter.tryAcquire()) { // a player who writes too fast is not heard, and not disconnected
                Chat.clean(text).ifPresent(it -> broadcastChat(sender, it));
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
            boolean takeOver = false;
            synchronized (lock) {
                if (state == State.CLOSED) {
                    return;
                }
                if (state == State.PENDING) {
                    pending--;
                } else {
                    left = seat;
                    takeOver = started && !closing;
                    OpenSeat open = seats.get(seat);
                    if (open != null && open.connection == this) {
                        if (takeOver) {
                            open.connection = null; // the seat stays valid for the player to come back
                        } else {
                            seats.remove(seat); // the token is used up
                        }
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
                if (takeOver) {
                    game.seatLeft(left);
                    broadcastChat(Chat.GAME, Messages.format("net.chat.left", settings.getPlayerName(left)));
                }
            }
        }
    }
}
