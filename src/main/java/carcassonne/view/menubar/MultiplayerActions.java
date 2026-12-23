package carcassonne.view.menubar;

import carcassonne.view.main.MainView;

/**
 * What the Multiplayer menu and the rest of a window need from the multiplayer part of the application. A window is
 * either the window of a host (or of a game without remote players), or the window of a remote player that joined a
 * game.
 */
public interface MultiplayerActions {

    /**
     * Tells whether this window is the game of a remote player. The host manages the game then: starting, aborting, saving,
     * replaying and changing the settings are not available.
     * @return true for the window of a remote player.
     */
    boolean isRemotePlayer();

    /**
     * Tells whether this window hosts a game with remote players, which has not ended.
     * @return true while hosting.
     */
    boolean isHosting();

    /**
     * Opens the dialog to host a game.
     * @param window is the window that hosts.
     */
    void host(MainView window);

    /**
     * Asks for a join code and opens a window for the game of a remote player.
     * @param window is the window the dialog belongs to.
     */
    void join(MainView window);

    /**
     * Leaves the game of a remote player: closes the window.
     */
    void leave();

    /**
     * Tells that the round has ended or was aborted. A host ends the game with its remote players then.
     */
    void roundEnded();
}
