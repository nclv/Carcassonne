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
    }

    private static final int MAX_SEAT = GameSettings.MAXIMAL_PLAYERS - 1;
    private static final int MAX_REASON_LENGTH = 64;

    private final Link link;
    private final EventDecoder decoder;
    private final RequestEncoder requests;
    private final String token;
    private final Listener listener;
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
                decoder.accept(line);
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
        listener.closed(reason);
    }
}
