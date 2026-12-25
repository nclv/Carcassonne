package carcassonne.multiplayer;

import carcassonne.control.ControllerFacade;
import carcassonne.model.MeepleKind;
import carcassonne.model.grid.GridDirection;
import carcassonne.model.terrain.RotationDirection;
import carcassonne.settings.GameSettings;

/**
 * The host side of the requests of one remote seat. It reads the lines of a {@link RequestEncoder} and passes them to
 * the restricted view of that seat, which only lets them act in the turn of the seat. The lines come from an untrusted
 * player: the command must be known, every value must be in range, and nothing else is accepted.
 */
public final class RequestDecoder {
    private static final int MAX_COORDINATE = 98;

    private final ControllerFacade seat;

    /**
     * Creates the decoder.
     * @param seat is the view for the remote seat, see {@code ControllerAdapter.forRemoteSeat}.
     */
    public RequestDecoder(ControllerFacade seat) {
        this.seat = seat;
    }

    /**
     * Applies one request line.
     * @param line is the line without a line break.
     * @throws ProtocolException if the line is not a valid request.
     */
    public void accept(String line) {
        Fields fields = new Fields(line);
        String command = fields.command();
        switch (command) {
            case Commands.PLACE_TILE -> {
                int x = fields.integer(0, MAX_COORDINATE);
                int y = fields.integer(0, MAX_COORDINATE);
                fields.finish();
                seat.requestTilePlacement(x, y);
            }
            case Commands.SELECT_TILE -> {
                int index = fields.integer(0, GameSettings.MAXIMAL_TILES_ON_HAND - 1);
                fields.finish();
                seat.requestTileSelection(index);
            }
            case Commands.ROTATE_TILE -> {
                RotationDirection direction = fields.enumeration(RotationDirection.class);
                fields.finish();
                seat.requestTileRotation(direction);
            }
            case Commands.PLACE_MEEPLE -> {
                GridDirection position = fields.enumeration(GridDirection.class);
                MeepleKind kind = fields.enumeration(MeepleKind.class);
                MeepleKind companion = fields.remaining() > 0 ? fields.enumeration(MeepleKind.class) : null;
                fields.finish();
                seat.requestMeeplePlacement(position, kind, companion);
            }
            case Commands.PLACE_TOWER -> {
                int x = fields.integer(0, MAX_COORDINATE);
                int y = fields.integer(0, MAX_COORDINATE);
                boolean meeple = fields.bool();
                fields.finish();
                seat.requestTowerAction(x, y, meeple);
            }
            case Commands.BUY_BACK -> {
                int jailer = fields.integer(0, GameSettings.MAXIMAL_PLAYERS - 1);
                MeepleKind kind = fields.enumeration(MeepleKind.class);
                fields.finish();
                seat.requestBuyBack(jailer, kind);
            }
            case Commands.CHOOSE_CAPTURE -> {
                int x = fields.integer(0, MAX_COORDINATE);
                int y = fields.integer(0, MAX_COORDINATE);
                boolean onTower = fields.bool();
                fields.finish();
                seat.requestCaptureChoice(x, y, onTower);
            }
            case Commands.SKIP -> {
                fields.finish();
                seat.requestSkip();
            }
            default -> throw new ProtocolException("Unknown request: " + command);
        }
    }
}
