package carcassonne.multiplayer;

import java.nio.file.Path;
import java.util.List;
import java.util.function.Consumer;

import carcassonne.control.ControllerFacade;
import carcassonne.model.MeepleKind;
import carcassonne.model.grid.GridDirection;
import carcassonne.model.terrain.RotationDirection;
import carcassonne.settings.GameSettings;

/**
 * The controller of a remote seat on the client: it turns the requests of the user interface into lines of the
 * protocol. The host reads them with a {@link RequestDecoder}. Managing the game (starting, aborting, saving and
 * replaying) is the business of the host, so those requests are ignored here.
 */
public final class RequestEncoder implements ControllerFacade {
    private final Consumer<String> transport;
    private final GameSettings settings;

    /**
     * Creates the encoder.
     * @param transport receives the lines, one call per line. It must not block.
     * @param settings are the settings of this client, which {@link #getSettings()} returns.
     */
    public RequestEncoder(Consumer<String> transport, GameSettings settings) {
        this.transport = transport;
        this.settings = settings;
    }

    @Override
    public void requestTilePlacement(int x, int y) {
        send(Commands.PLACE_TILE, x, y);
    }

    @Override
    public void requestTileSelection(int index) {
        send(Commands.SELECT_TILE, index);
    }

    @Override
    public void requestTileRotation(RotationDirection direction) {
        send(Commands.ROTATE_TILE, direction);
    }

    @Override
    public void requestMeeplePlacement(GridDirection position, MeepleKind kind, MeepleKind companion) {
        if (companion == null) {
            send(Commands.PLACE_MEEPLE, position, kind);
        } else {
            send(Commands.PLACE_MEEPLE, position, kind, companion);
        }
    }

    @Override
    public void requestTowerAction(int x, int y, boolean meeple) {
        send(Commands.PLACE_TOWER, x, y, meeple);
    }

    @Override
    public void requestBuyBack(int jailer, MeepleKind kind) {
        send(Commands.BUY_BACK, jailer, kind);
    }

    @Override
    public void requestCaptureChoice(int x, int y, boolean onTower) {
        send(Commands.CHOOSE_CAPTURE, x, y, onTower);
    }

    @Override
    public void requestSkip() {
        send(Commands.SKIP);
    }

    @Override
    public void requestNewRound() {
        // only the host starts rounds
    }

    @Override
    public void requestAbortGame() {
        // only the host aborts games
    }

    @Override
    public void requestReplayGameRecord(Path file) {
        // only the host replays games
    }

    @Override
    public void requestSaveGameRecord(Path file) {
        // only the host saves games
    }

    @Override
    public GameSettings getSettings() {
        return settings;
    }

    private void send(Object... tokens) {
        transport.accept(Wire.join(List.of(tokens)));
    }
}
