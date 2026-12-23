package carcassonne.multiplayer.relay;

import java.time.Duration;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;

import carcassonne.control.ControllerFacade;
import carcassonne.control.GameUserInterface;
import carcassonne.multiplayer.Admission;
import carcassonne.multiplayer.ClientSession;
import carcassonne.multiplayer.Link;
import carcassonne.multiplayer.LinkListener;
import carcassonne.multiplayer.ProtocolException;
import carcassonne.multiplayer.crypto.NoiseException;
import carcassonne.settings.GameSettings;

/**
 * The game of a remote player: it connects to the relay with a join code, runs the encrypted handshake with the host,
 * and then presents the game of the host on a {@link GameUserInterface} and sends the requests of the player to the
 * host. It puts together {@link WebSocketLink}, {@link SecureLink} and {@link ClientSession}.
 * <p>
 * The player cannot manage the game: starting, aborting, saving and replaying are the business of the host. If the
 * connection ends, for any reason, {@link Listener#closed} says so once. Its calls come from threads of the network.
 */
public final class JoinedGame {
    /** Tells the user interface of the player how the connection goes. */
    public interface Listener {
        /**
         * The host has accepted the player.
         * @param seat is the number of the player of the seat.
         */
        void joined(int seat);

        /**
         * The connection ended, because the host left, the game is over, the join code was refused or the network failed.
         * @param reason says why in a few words.
         */
        void closed(String reason);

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
         * The player joined with an invitation code, and the connection to the host is encrypted. The player has to say these
         * words to the host, who lets the player in only if they are the same on the screen of the host. Called once.
         * @param words are three words, separated by spaces.
         */
        default void verification(String words) {
            // ignored by default
        }
    }

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);
    private static final Duration HANDSHAKE_TIMEOUT = Duration.ofSeconds(10);

    private final ClientSession session;
    private final ScheduledExecutorService timer;

    private JoinedGame(ClientSession session, ScheduledExecutorService timer) {
        this.session = session;
        this.timer = timer;
    }

    /**
     * Joins a game through the relay. The connection is made in the background, so this returns at once.
     * @param code is the join code from the host.
     * @param target presents the game of the host, for example the Swing user interface of the player.
     * @param settings are the settings of this player, which the rules and names of the host are set in.
     * @param listener is told how the connection goes.
     * @return the game of the player.
     * @throws NoiseException if the encryption cannot start.
     */
    public static JoinedGame join(JoinCode code, GameUserInterface target, GameSettings settings, Listener listener) throws NoiseException {
        return join(WebSocketLink.connect(code.uri(), null, CONNECT_TIMEOUT), code, target, settings, listener);
    }

    /**
     * Joins a game with an invitation code: finds the room of the code on the relay and connects to it. The host has to let
     * the player in, see {@link Listener#verification}. Finding the room takes a moment, so do not call this on the event
     * dispatch thread.
     * @param relayHost is the host name of the relay.
     * @param inviteCode is the invitation code as typed.
     * @param name is the name of the player, which the host sees.
     * @param target presents the game of the host.
     * @param settings are the settings of this player.
     * @param listener is told how the connection goes.
     * @return the game of the player.
     * @throws RelayApi.RelayException if the relay could not be reached, or knows no room with this code.
     * @throws NoiseException if the encryption cannot start.
     * @throws IllegalArgumentException if the relay address or the code is not valid.
     */
    public static JoinedGame join(String relayHost, String inviteCode, String name, GameUserInterface target, GameSettings settings,
            Listener listener) throws RelayApi.RelayException, NoiseException {
        String host = JoinCode.checkHost(relayHost);
        String code = InviteCode.parse(inviteCode).orElseThrow(() -> new IllegalArgumentException("This is not an invitation code."));
        String roomId = RelayApi.resolve(host, code)
                .orElseThrow(() -> new RelayApi.RelayException(RelayApi.RelayException.Kind.NOT_FOUND, "No game has this code.", null));
        return join(WebSocketLink.connect(JoinCode.uriOf(host, roomId), null, CONNECT_TIMEOUT), roomId, code, name, target, settings, listener);
    }

    /**
     * Joins a game with an invitation code over a connection that already exists.
     * @param carrier is the connection to the room.
     * @param roomId is the id of the room.
     * @param code is the invitation code in its standard form.
     * @param name is the name of the player.
     * @param target presents the game of the host.
     * @param settings are the settings of this player.
     * @param listener is told how the connection goes.
     * @return the game of the player.
     * @throws NoiseException if the encryption cannot start.
     */
    public static JoinedGame join(Link carrier, String roomId, String code, String name, GameUserInterface target, GameSettings settings,
            Listener listener) throws NoiseException {
        ScheduledExecutorService timer = newTimer();
        ClientSession[] holder = new ClientSession[1];
        SecureLink link;
        try {
            link = SecureLink.connectVisitor(carrier, roomId, timer, HANDSHAKE_TIMEOUT, secure -> listener.verification(secure.verificationWords()));
        } catch (NoiseException exception) {
            timer.shutdown();
            throw exception;
        }
        ClientSession session = new ClientSession(link, target, settings, sessionListener(listener, timer));
        holder[0] = session;
        link.listen(new LinkListener() {
            @Override
            public void onLine(String line) {
                try {
                    Admission.parseAnswer(line).ifPresentOrElse(session::start, () -> session.abort("The host did not let you in."));
                } catch (ProtocolException exception) {
                    session.abort("The host did not answer as expected.");
                }
            }

            @Override
            public void onClose() {
                session.abort("The connection ended.");
            }
        });
        link.send(Admission.request(code, name));
        return new JoinedGame(holder[0], timer);
    }

    private static ScheduledExecutorService newTimer() {
        return Executors.newSingleThreadScheduledExecutor(task -> {
            Thread thread = new Thread(task, "joined-game-timer");
            thread.setDaemon(true);
            return thread;
        });
    }

    private static ClientSession.Listener sessionListener(Listener listener, ScheduledExecutorService timer) {
        return new ClientSession.Listener() {
            @Override
            public void joined(int seat) {
                listener.joined(seat);
            }

            @Override
            public void closed(String reason) {
                timer.shutdown();
                listener.closed(reason);
            }

            @Override
            public void chat(int sender, String text) {
                listener.chat(sender, text);
            }
        };
    }

    /**
     * Joins a game over a connection that already exists, for example to the relay.
     * @param carrier is the connection to the relay, which the join code is for.
     * @param code is the join code from the host.
     * @param target presents the game of the host.
     * @param settings are the settings of this player.
     * @param listener is told how the connection goes.
     * @return the game of the player.
     * @throws NoiseException if the encryption cannot start.
     */
    public static JoinedGame join(Link carrier, JoinCode code, GameUserInterface target, GameSettings settings, Listener listener)
            throws NoiseException {
        ScheduledExecutorService timer = newTimer();
        SecureLink link;
        try {
            link = SecureLink.connect(carrier, code, timer, HANDSHAKE_TIMEOUT);
        } catch (NoiseException exception) {
            timer.shutdown();
            throw exception;
        }
        ClientSession session = new ClientSession(link, target, settings, code.keyText(), sessionListener(listener, timer));
        JoinedGame game = new JoinedGame(session, timer);
        session.start();
        return game;
    }

    /**
     * Writes a message in the chat of the game. The host passes it on to everybody.
     * @param text is the text, which is cleaned and cut.
     */
    public void say(String text) {
        session.say(text);
    }

    /**
     * Gives the controller for the user interface of the player: it sends the requests to the host.
     * @return the controller.
     */
    public ControllerFacade controls() {
        return session.controls();
    }

    /**
     * Leaves the game.
     */
    public void leave() {
        session.leave();
        timer.shutdown();
    }
}
