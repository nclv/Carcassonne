package carcassonne.view;

import java.nio.file.Path;

import carcassonne.control.ControllerFacade;
import carcassonne.model.MeepleKind;
import carcassonne.model.grid.GridDirection;
import carcassonne.model.terrain.RotationDirection;
import carcassonne.settings.GameSettings;

/**
 * The controller of the window of a remote player. The views need a controller before the connection to the host
 * exists, because the connection needs the views. This one has the settings of the player at once, and forwards the
 * requests once the connection is there. Before that, and after the connection has ended, requests are dropped.
 */
final class RemoteControls implements ControllerFacade {
    private final GameSettings settings;
    private volatile ControllerFacade target;

    RemoteControls(GameSettings settings) {
        this.settings = settings;
    }

    /**
     * Sets the controller that sends the requests to the host.
     * @param target is that controller.
     */
    void connect(ControllerFacade target) {
        this.target = target;
    }

    @Override
    public void requestAbortGame() {
        forward(ControllerFacade::requestAbortGame);
    }

    @Override
    public void requestMeeplePlacement(GridDirection position, MeepleKind kind, MeepleKind companion) {
        forward(it -> it.requestMeeplePlacement(position, kind, companion));
    }

    @Override
    public void requestTowerAction(int x, int y, boolean meeple) {
        forward(it -> it.requestTowerAction(x, y, meeple));
    }

    @Override
    public void requestBuyBack(int jailer, MeepleKind kind) {
        forward(it -> it.requestBuyBack(jailer, kind));
    }

    @Override
    public void requestCaptureChoice(int x, int y, boolean onTower) {
        forward(it -> it.requestCaptureChoice(x, y, onTower));
    }

    @Override
    public void requestNewRound() {
        forward(ControllerFacade::requestNewRound);
    }

    @Override
    public void requestReplayGameRecord(Path file) {
        forward(it -> it.requestReplayGameRecord(file));
    }

    @Override
    public void requestSaveGameRecord(Path file) {
        forward(it -> it.requestSaveGameRecord(file));
    }

    @Override
    public void requestSkip() {
        forward(ControllerFacade::requestSkip);
    }

    @Override
    public void requestTilePlacement(int x, int y) {
        forward(it -> it.requestTilePlacement(x, y));
    }

    @Override
    public void requestTileSelection(int index) {
        forward(it -> it.requestTileSelection(index));
    }

    @Override
    public void requestTileRotation(RotationDirection direction) {
        forward(it -> it.requestTileRotation(direction));
    }

    @Override
    public GameSettings getSettings() {
        return settings;
    }

    private void forward(java.util.function.Consumer<ControllerFacade> request) {
        ControllerFacade current = target;
        if (current != null) {
            request.accept(current);
        }
    }
}
