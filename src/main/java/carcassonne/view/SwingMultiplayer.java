package carcassonne.view;

import carcassonne.control.MainController;
import carcassonne.control.SeatRoutingUserInterface;
import carcassonne.multiplayer.relay.HostedGame;
import carcassonne.multiplayer.relay.RelayApi;
import carcassonne.settings.GameSettings;
import carcassonne.view.main.MainView;
import carcassonne.view.menubar.MultiplayerActions;
import carcassonne.view.tertiary.HostGameDialog;
import carcassonne.view.tertiary.JoinGameDialog;

/**
 * The multiplayer part of the window of a host, or of a game without remote players: it hosts a game on a relay and
 * opens the windows of games that this player joins. All calls come from the event dispatch thread.
 */
final class SwingMultiplayer implements MultiplayerActions {
    private final MainController controller;
    private final GameSettings settings;
    private volatile SeatRoutingUserInterface router;
    private HostGameDialog dialog;

    SwingMultiplayer(MainController controller, GameSettings settings) {
        this.controller = controller;
        this.settings = settings;
    }

    /**
     * Sets the user interface that sends the events to the remote seats. It exists after the views, which need this object.
     * @param router is the user interface of the host.
     */
    void setRouter(SeatRoutingUserInterface router) {
        this.router = router;
    }

    /**
     * Tells whether a seat is played by a remote player. The views of the host ignore their requests in the turn of such a
     * seat.
     * @param seat is the number of the player of the seat.
     * @return true if the seat is remote.
     */
    boolean isRemoteSeat(int seat) {
        SeatRoutingUserInterface current = router;
        return current != null && current.isRemote(seat);
    }

    @Override
    public boolean isRemotePlayer() {
        return false;
    }

    @Override
    public boolean isHosting() {
        return dialog != null && dialog.isHosting();
    }

    @Override
    public void host(MainView window) {
        if (dialog == null) {
            dialog = new HostGameDialog(window, settings, this::open);
        }
        dialog.showDialog();
    }

    @Override
    public void join(MainView window) {
        JoinGameDialog.ask(window).ifPresent(SwingApplication::openRemoteWindow);
    }

    @Override
    public void leave() {
        // only the window of a remote player can be left
    }

    @Override
    public void roundEnded() {
        if (dialog != null) {
            dialog.roundEnded();
        }
    }

    private HostedGame open(String relayHost, String accessKey, HostedGame.Listener listener) throws RelayApi.RelayException {
        return HostedGame.open(controller, router, relayHost, accessKey, listener);
    }
}
