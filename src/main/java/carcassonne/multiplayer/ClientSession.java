package carcassonne.multiplayer;

import java.util.List;

import carcassonne.control.ControllerFacade;
import carcassonne.control.GameUserInterface;
import carcassonne.settings.GameSettings;

/**
 * The client side of a game with a remote seat. It introduces the client to the host with the secret join token, and
 * after the host has accepted it, it passes the events of the host to a {@link GameUserInterface} and the requests of
 * the user to the host. The host is trusted for the game, but every line it sends is still checked. If anything is
 * wrong, the connection is closed and {@link Listener#closed} says why.
 */
public final class ClientSession implements LinkListener {

    /**
     * Tells the user interface of the client how the session goes. The calls come from the thread of the transport.
     */
    public interface Listener {
        /**
         * The host accepted the client.
         * @param seat is the number of the player of the seat.
         */
        void joined(int seat);

        /**
         * The session is over, by a rejection, an error or because the connection ended. It is called once.
         * @param reason says why in a few words.
         */
        void closed(String reason);

        /**
         * A message arrived in the chat of the game. The text is clean and short, and the sender is who the host says it is.
         * @param sender is the number of the player of the seat, {@link Chat#HOST} or {@link Chat#GAME}.
         * @param text is the text.
         */
        default void chat(int sender, String text) {
            // ignored by default
        }
    }

    private static final int MAX_SEAT = GameSettings.MAXIMAL_PLAYERS - 1;
    private static final int MAX_REASON_LENGTH = 64;

    private final Link link;
    private final EventDecoder decoder;
    private final RequestEncoder requests;
    private final Listener listener;
    private String token;
    private boolean joined;
    private boolean closed;

    /**
     * Creates the session and starts the introduction.
     * @param link is the connection to the host.
     * @param target is the user interface that presents the game.
     * @param settings are the settings of this client, which the host's rules and names are set in.
     * @param token is the secret join token of the seat.
     * @param listener is told how the session goes.
     */
    public ClientSession(Link link, GameUserInterface target, GameSettings settings, String token, Listener listener) {
        this.link = link;
        this.token = token;
        this.listener = listener;
        decoder = new EventDecoder(target, settings);
        requests = new RequestEncoder(link::send, settings);
    }

    /**
     * Creates the session for a player who does not have the token yet: the host gives it when it lets the player in, and
     * {@link #start(String)} starts the introduction.
     * @param link is the connection to the host.
     * @param target is the user interface that presents the game.
     * @param settings are the settings of this client, which the host's rules and names are set in.
     * @param listener is told how the session goes.
     */
    public ClientSession(Link link, GameUserInterface target, GameSettings settings, Listener listener) {
        this(link, target, settings, null, listener);
    }

    /**
     * Starts listening and sends the introduction with a token that the host gave.
     * @param newToken is the secret join token of the seat.
     */
    public void start(String newToken) {
        token = newToken;
        start();
    }

    /**
     * Ends the session with a reason, before it has started or while it goes on.
     * @param reason says why in a few words.
     */
    public void abort(String reason) {
        close(reason);
    }

    /**
     * Starts listening and sends the introduction.
     */
    public void start() {
        link.listen(this);
        link.send(Wire.join(List.of(Commands.HELLO, Commands.PROTOCOL_VERSION, token)));
    }

    /**
     * Gives the controller for the user interface of this client: it sends the requests of the user to the host.
     * @return the controller.
     */
    public ControllerFacade controls() {
        return requests;
    }

    /**
     * Ends the session.
     */
    public void leave() {
        close("The player left.");
    }

    @Override
    public synchronized void onLine(String line) {
        if (closed) {
            return;
        }
        try {
            if (joined) {
                if (line.startsWith(Commands.CHAT_MESSAGE + " ")) {
                    chatMessage(line);
                } else {
                    decoder.accept(line);
                }
            } else {
                introduction(line);
            }
        } catch (ProtocolException exception) {
            close("Protocol error: " + exception.getMessage());
        }
    }

    @Override
    public void onClose() {
        close("The connection ended.");
    }

    /**
     * Writes a message in the chat of the game. The host passes it on to everybody, with the seat of this player as the
     * sender.
     * @param text is the text, which is cleaned and cut. Nothing is sent for a text that is empty after that.
     */
    public void say(String text) {
        Chat.clean(text).ifPresent(it -> link.send(Wire.join(List.of(Commands.CHAT, it))));
    }

    private void chatMessage(String line) {
        Fields fields = new Fields(line);
        fields.command();
        int sender = fields.integer(Chat.HOST, MAX_SEAT);
        String text = fields.text(1, Chat.MAX_RAW_LENGTH);
        if (fields.remaining() > 0) { // the name of the sender, which the player may not know yet
            decoder.rememberName(sender == Chat.HOST ? 0 : sender, fields.text(0, Admission.MAX_NAME_LENGTH * 4));
        }
        fields.finish();
        Chat.clean(text).ifPresent(it -> listener.chat(sender, it)); // the host is trusted, but the text is cleaned again
    }

    private void introduction(String line) {
        Fields fields = new Fields(line);
        String command = fields.command();
        if (Commands.WELCOME.equals(command)) {
            int seat = fields.integer(0, MAX_SEAT);
            fields.finish();
            joined = true;
            listener.joined(seat);
        } else if (Commands.REJECT.equals(command)) {
            String reason = fields.text(1, MAX_REASON_LENGTH);
            fields.finish();
            close("The host refused the player: " + reason);
        } else {
            throw new ProtocolException("The host did not answer with a welcome.");
        }
    }

    private void close(String reason) {
        synchronized (this) {
            if (closed) {
                return;
            }
            closed = true;
        }
        link.close();
        listener.closed(Plain.line(reason)); // the reason can quote the host, and it is shown in a message window
    }
}
