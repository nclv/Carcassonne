package carcassonne.view;

import java.awt.event.WindowEvent;

import carcassonne.view.main.MainView;
import carcassonne.view.menubar.MultiplayerActions;

/**
 * The multiplayer part of the window of a remote player: it cannot manage the game and can only leave it.
 */
final class RemoteWindowActions implements MultiplayerActions {
    private MainView window;

    /**
     * Sets the window that closing leaves the game with.
     * @param window is the window of the remote player.
     */
    void setWindow(MainView window) {
        this.window = window;
    }

    @Override
    public boolean isRemotePlayer() {
        return true;
    }

    @Override
    public boolean isHosting() {
        return false;
    }

    @Override
    public void host(MainView mainView) {
        // not available in the window of a remote player
    }

    @Override
    public void join(MainView mainView) {
        // not available in the window of a remote player
    }

    @Override
    public void leave() {
        if (window != null) {
            window.dispatchEvent(new WindowEvent(window, WindowEvent.WINDOW_CLOSING));
        }
    }

    @Override
    public void roundEnded() {
        // the host ends the game with the remote players
    }
}
