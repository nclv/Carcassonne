package carcassonne.multiplayer.relay;

import java.security.SecureRandom;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

import carcassonne.control.MainController;
import carcassonne.control.SeatRoutingUserInterface;
import carcassonne.multiplayer.HostSession;
import carcassonne.multiplayer.Link;
import carcassonne.multiplayer.SessionListener;

/**
 * A game that the host plays with remote players through the relay: it opens a room on the relay, gives out one join
 * code per remote seat, and starts the game when every seat has its player. It puts together {@link WebSocketLink},
 * {@link RelayHost}, {@link SecureHost} and {@link HostSession}.
 * <p>
 * The policy of the game:
 * <ul>
 * <li>Players can only join before the game starts, and a join code works once.</li>
 * <li>When a remote player leaves before the start, the seat can be opened again. When a player leaves a game that is
 * running, nothing stops: the computer plays the seat from then on, and the chat tells the others.</li>
 * <li>When the round ends or the host stops the game, {@link #closeLater} ends the connections of all remote players
 * after the last events were sent.</li>
 * <li>If the connection to the relay is lost, {@link Listener#relayLost()} is called, and the players that are
 * connected are disconnected with it.</li>
 * </ul>
 * All calls of the {@link Listener} come from threads of the network, not from the event dispatch thread.
 */
public final class HostedGame {
    /** Tells the user interface of the host how the game with the remote players goes. */
    public interface Listener {
        /**
         * A remote player has joined a seat.
         * @param seat is the number of the player of the seat.
         */
        void seatJoined(int seat);

        /**
         * A remote player has left, or the seat was closed. Before the start the seat can be opened again; during the game the
         * computer plays it from now on.
         * @param seat is the number of the player of the seat.
         * @param reason says why in a few words.
         */
        void seatLeft(int seat, String reason);

        /**
         * A message was written in the chat of the game.
         * @param sender is the number of the player of the seat, {@link carcassonne.multiplayer.Chat#HOST} or
         * {@link carcassonne.multiplayer.Chat#GAME}.
         * @param text is the clean text.
         */
        default void chat(int sender, String text) {
            // ignored by default
        }

        /**
         * A player asks to join a seat with an invitation code. The host has to compare the words and decide. Without an answer
         * the request is refused after a few minutes.
         * @param visit is the request, which the host approves or rejects.
         */
        default void visitRequested(Visit visit) {
            visit.reject();
        }

        /**
         * The connection to the relay ended, so nobody can join any more and the connected players are gone.
         */
        void relayLost();
    }

    /**
     * What a seat is invited with: the short code, which the host has to approve, and the long code, which needs no
     * approval.
     */
    public record Invitation(String code, JoinCode secureCode) {
        @Override
        public String toString() {
            return "Invitation[" + code + "]"; // never the secure code
        }
    }

    /** Registers an invitation code with the relay, so that players can find the room with it. */
    @FunctionalInterface
    public interface CodeRegistry {
        /**
         * Registers a code.
         * @param code is the code in its standard form.
         * @throws RelayApi.RelayException if the code is used already, or the relay refused.
         */
        void register(String code) throws RelayApi.RelayException;
    }

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);
    private static final Duration HANDSHAKE_TIMEOUT = Duration.ofSeconds(10);
    private static final int MAX_PENDING_HANDSHAKES = 4;
    private static final int TIMER_THREADS = 2;
    private static final int CODE_ATTEMPTS = 5;

    private final String relayHost;
    private final SecureHost secureHost;
    private final HostSession session;
    private final RelayHost relayEnd;
    private final BooleanSupplier relayOpen;
    private final ScheduledExecutorService timer;
    private final CodeRegistry registry;
    private final SecureRandom random = new SecureRandom();

    /**
     * Creates the game over a connection to the relay that already exists. Call {@link #start()} to begin. Invitation codes
     * are accepted without telling the relay, so players can only join with the long codes.
     * @param controller is the controller of the game of the host.
     * @param router is the user interface of the host, which the controller was connected to.
     * @param relay is the connection to the relay, on which this host is the host of the room.
     * @param relayOpen tells whether the relay has accepted the connection.
     * @param relayHost is the host name of the relay, for the join codes.
     * @param roomId is the id of the room, which is part of every handshake.
     * @param timer runs the time limits.
     * @param listener is told how the game goes.
     */
    public HostedGame(MainController controller, SeatRoutingUserInterface router, Link relay, BooleanSupplier relayOpen, String relayHost,
            String roomId, ScheduledExecutorService timer, Listener listener) {
        this(controller, router, relay, relayOpen, relayHost, roomId, timer, listener, _ -> {
        });
    }

    /**
     * Creates the game over a connection to the relay that already exists.
     * @param controller is the controller of the game of the host.
     * @param router is the user interface of the host, which the controller was connected to.
     * @param relay is the connection to the relay, on which this host is the host of the room.
     * @param relayOpen tells whether the relay has accepted the connection.
     * @param relayHost is the host name of the relay, for the join codes.
     * @param roomId is the id of the room, which is part of every handshake.
     * @param timer runs the time limits.
     * @param listener is told how the game goes.
     * @param registry registers the invitation codes with the relay.
     */
    public HostedGame(MainController controller, SeatRoutingUserInterface router, Link relay, BooleanSupplier relayOpen, String relayHost,
            String roomId, ScheduledExecutorService timer, Listener listener, CodeRegistry registry) {
        this.relayHost = relayHost;
        this.relayOpen = relayOpen;
        this.timer = timer;
        this.registry = registry;
        session = HostSession.forController(controller, router, timer, new SessionListener() {
            @Override
            public void joined(int seat) {
                listener.seatJoined(seat);
            }

            @Override
            public void left(int seat, String reason) {
                listener.seatLeft(seat, reason);
            }

            @Override
            public void chat(int sender, String text) {
                listener.chat(sender, text);
            }
        });
        secureHost = new SecureHost(session, roomId, timer, HANDSHAKE_TIMEOUT, MAX_PENDING_HANDSHAKES);
        secureHost.setVisitListener(listener::visitRequested);
        relayEnd = new RelayHost(relay, secureHost::accept, listener::relayLost);
    }

    /**
     * Makes a room on the relay and connects to it as its host. The connection is made in the background:
     * {@link #isRelayOpen()} tells when the relay has accepted it. Asking the relay for the room takes a moment, so do not
     * call this on the event dispatch thread.
     * @param controller is the controller of the game of the host.
     * @param router is the user interface of the host, which the controller was connected to.
     * @param relayHost is the host name of the relay, with a port only for a relay on the local machine.
     * @param accessKey is the access key of a relay that asks for one, otherwise null or empty. It is not kept.
     * @param listener is told how the game goes.
     * @return the game, which has no open seats yet.
     * @throws RelayApi.RelayException if the relay could not be reached or refused to make a room.
     * @throws IllegalArgumentException if the host name is not valid.
     */
    public static HostedGame open(MainController controller, SeatRoutingUserInterface router, String relayHost, String accessKey, Listener listener)
            throws RelayApi.RelayException {
        String host = JoinCode.checkHost(relayHost);
        RelayApi.Room room = RelayApi.createRoom(host, accessKey);
        ScheduledExecutorService timer = Executors.newScheduledThreadPool(TIMER_THREADS, task -> {
            Thread thread = new Thread(task, "hosted-game-timer");
            thread.setDaemon(true);
            return thread;
        });
        WebSocketLink socket = WebSocketLink.connect(JoinCode.uriOf(host, room.roomId()), room.hostToken(), CONNECT_TIMEOUT);
        HostedGame game = new HostedGame(controller, router, socket, socket::isOpen, host, room.roomId(), timer, listener,
                code -> RelayApi.registerCodes(host, room, List.of(code)));
        game.start();
        return game;
    }

    /**
     * Starts to listen to the relay.
     */
    public void start() {
        relayEnd.start();
    }

    /**
     * Tells whether the relay has accepted the host, which is the moment players can join.
     * @return true while the connection to the relay is open.
     */
    public boolean isRelayOpen() {
        return relayOpen.getAsBoolean();
    }

    /**
     * Opens a seat for a remote player.
     * @param seat is the number of the player of the seat, a human player.
     * @return the join code for the remote player. It contains a secret: give it to that player only.
     * @throws IllegalStateException if the seat cannot be opened, for example because the game has started.
     */
    public JoinCode openSeat(int seat) {
        return secureHost.openSeat(seat, relayHost);
    }

    /**
     * Opens a seat for a remote player and gives it an invitation code that players can say and type. The player has to be
     * let in by the host, after they compared words. The long code of the invitation needs no approval. Registering the
     * code takes a moment, so do not call this on the event dispatch thread.
     * @param seat is the number of the player of the seat, a human player.
     * @return the invitation.
     * @throws RelayApi.RelayException if the relay refused the code.
     * @throws IllegalStateException if the seat cannot be opened, for example because the game has started.
     */
    public Invitation invite(int seat) throws RelayApi.RelayException {
        JoinCode secureCode = secureHost.openSeat(seat, relayHost);
        try {
            for (int attempt = 1;; attempt++) {
                String code = InviteCode.random(random);
                try {
                    registry.register(code);
                    secureHost.addInvitation(seat, code);
                    return new Invitation(code, secureCode);
                } catch (RelayApi.RelayException exception) {
                    if (exception.kind() != RelayApi.RelayException.Kind.TAKEN || attempt == CODE_ATTEMPTS) {
                        throw exception;
                    }
                }
            }
        } catch (RelayApi.RelayException | RuntimeException exception) {
            secureHost.closeSeat(seat);
            throw exception;
        }
    }

    /**
     * Closes a seat again, which disconnects its player.
     * @param seat is the number of the player of the seat.
     */
    public void closeSeat(int seat) {
        secureHost.closeSeat(seat);
    }

    /**
     * Writes a message in the chat of the game as the host. Every remote player gets it, and so does the listener.
     * @param text is the text, which is cleaned and cut.
     */
    public void say(String text) {
        session.say(text);
    }

    /**
     * Tells whether every open seat has its player.
     * @return true if no open seat is waiting.
     */
    public boolean isReady() {
        return session.isReady();
    }

    /**
     * Starts the first round. From then on, nobody can join.
     * @throws IllegalStateException if an open seat has no player yet.
     */
    public void startGame() {
        session.startGame();
    }

    /**
     * Ends the game with the remote players after a pause, which lets the last events (the end of the game, the scores)
     * reach them first. Everything is closed then: the seats, the connection to the relay and the room.
     * @param delay is how long to wait.
     */
    public void closeLater(Duration delay) {
        timer.schedule(this::close, delay.toMillis(), TimeUnit.MILLISECONDS);
    }

    /**
     * Ends the game with the remote players at once: closes the seats, the connection to the relay and with it the room.
     */
    public void close() {
        secureHost.close();
        relayEnd.close();
        timer.shutdown();
    }
}
