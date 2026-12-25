package carcassonne.control;

import java.nio.file.Path;
import java.util.OptionalInt;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntPredicate;

import carcassonne.model.MeepleKind;
import carcassonne.model.grid.GridDirection;
import carcassonne.model.terrain.RotationDirection;
import carcassonne.settings.GameSettings;
import carcassonne.util.ErrorReportingRunnable;
import carcassonne.util.Messages;

/**
 * ControllerFacade adapter for user interfaces that runs every request on a single game logic thread and delegates it
 * to the real controller. Errors during a request are passed to an error handler.
 */
public class ControllerAdapter implements ControllerFacade {

    private final MainController controller;
    private static final String REQUEST_ERROR_KEY = "game.requestError";
    private final Executor service;
    private final Consumer<String> errorHandler;

    /**
     * Creates the controller adapter from an original controller.
     * @param controller is the original to which all calls are delegated to.
     * @param errorHandler receives the message of an error that occurred during a request.
     */
    ControllerAdapter(MainController controller, Consumer<String> errorHandler) {
        this(controller, errorHandler, Executors.newSingleThreadExecutor());
    }

    /**
     * Creates the controller adapter with a specific executor, which must run the requests one after the other.
     * @param controller is the original to which all calls are delegated to.
     * @param errorHandler receives the message of an error that occurred during a request.
     * @param executor runs the requests, e.g. directly in the calling thread for tests.
     */
    ControllerAdapter(MainController controller, Consumer<String> errorHandler, Executor executor) {
        this.controller = controller;
        this.errorHandler = errorHandler;
        service = executor;
    }

    /**
     * Creates a view for one remote seat. Its requests only take effect while it is the turn of that seat, which is checked
     * on the game logic thread right before the request runs, so a late request cannot act in the turn of another seat. It
     * cannot start, abort, save or replay a game and has no access to the settings.
     * @param seat is the number of the player of the seat.
     * @return the restricted view.
     */
    ControllerFacade forRemoteSeat(int seat) {
        return new SeatView(it -> it == seat, false);
    }

    /**
     * Creates the view of the host for the seats that are not remote. Like {@link #forRemoteSeat(int)} it ignores requests
     * in the turn of a remote seat, but it can still manage the game and, between turns, skip the game over statistics.
     * @param remoteSeat tells which seats are controlled by a remote user interface.
     * @return the restricted view.
     */
    ControllerFacade forLocalSeats(IntPredicate remoteSeat) {
        return new SeatView(remoteSeat.negate(), true);
    }

    @Override
    public void requestAbortGame() {
        controller.requestAsynchronousAbort(); // require for AI vs. AI play where the thread never pauses
        runInBackground(controller::requestAbortGame);
    }

    @Override
    public void requestMeeplePlacement(GridDirection position, MeepleKind kind, MeepleKind companion) {
        runInBackground(() -> controller.requestMeeplePlacement(position, kind, companion));

    }

    @Override
    public void requestTowerAction(int x, int y, boolean meeple) {
        runInBackground(() -> controller.requestTowerAction(x, y, meeple));
    }

    @Override
    public void requestBuyBack(int jailer, MeepleKind kind) {
        runInBackground(() -> controller.requestBuyBack(jailer, kind));
    }

    @Override
    public void requestCaptureChoice(int x, int y, boolean onTower) {
        runInBackground(() -> controller.requestCaptureChoice(x, y, onTower));
    }

    @Override
    public void requestNewRound() {
        runInBackground(controller::requestNewRound);
    }

    @Override
    public void requestSkip() {
        runInBackground(controller::requestSkip);
    }

    /**
     * Lets the computer play a seat for the rest of the round, on the game logic thread.
     * @param seat is the number of the player of the seat.
     */
    void takeOverWithComputer(int seat) {
        runInBackground(() -> controller.applyTakeOver(seat));
    }

    /**
     * Brings a returning remote player up to date and gives the seat back, on the game logic thread.
     * @param seat is the number of the player of the seat.
     * @param snapshot receives the situation of the game.
     * @param attach connects the live events and tells whether that worked.
     */
    void returnSeat(int seat, GameUserInterface snapshot, BooleanSupplier attach) {
        runInBackground(() -> controller.applyReturn(seat, snapshot, attach));
    }

    @Override
    public void requestReplayGameRecord(Path file) {
        runInBackground(() -> controller.requestReplayGameRecord(file));
    }

    @Override
    public void requestSaveGameRecord(Path file) {
        runInBackground(() -> controller.requestSaveGameRecord(file));
    }

    @Override
    public void requestTilePlacement(int x, int y) {
        runInBackground(() -> controller.requestTilePlacement(x, y));
    }

    @Override
    public void requestTileSelection(int index) {
        runInBackground(() -> controller.requestTileSelection(index));
    }

    @Override
    public void requestTileRotation(RotationDirection direction) {
        runInBackground(() -> controller.requestTileRotation(direction));
    }

    @Override
    public GameSettings getSettings() {
        return controller.getSettings(); // TODO (HIGH) [THREADING] Should this be on view thread?
    }

    private void runInBackground(Runnable task) {
        service.execute(new ErrorReportingRunnable(task, Messages.get(REQUEST_ERROR_KEY) + System.lineSeparator(), errorHandler));
    }

    // runs the action only if the turn belongs to an allowed seat; outside of turns only the host may act
    private void runForSeat(IntPredicate allowedSeat, boolean allowedOutsideOfTurns, Runnable action) {
        runInBackground(() -> {
            OptionalInt activeSeat = controller.getActiveSeat();
            if (activeSeat.isPresent() ? allowedSeat.test(activeSeat.getAsInt()) : allowedOutsideOfTurns) {
                action.run();
            }
        });
    }

    private final class SeatView implements ControllerFacade {
        private final IntPredicate allowedSeat;
        private final boolean management;

        private SeatView(IntPredicate allowedSeat, boolean management) {
            this.allowedSeat = allowedSeat;
            this.management = management;
        }

        @Override
        public void requestAbortGame() {
            if (management) {
                ControllerAdapter.this.requestAbortGame();
            }
        }

        @Override
        public void requestNewRound() {
            if (management) {
                ControllerAdapter.this.requestNewRound();
            }
        }

        @Override
        public void requestReplayGameRecord(Path file) {
            if (management) {
                ControllerAdapter.this.requestReplayGameRecord(file);
            }
        }

        @Override
        public void requestSaveGameRecord(Path file) {
            if (management) {
                ControllerAdapter.this.requestSaveGameRecord(file);
            }
        }

        @Override
        public void requestMeeplePlacement(GridDirection position, MeepleKind kind, MeepleKind companion) {
            runForSeat(allowedSeat, management, () -> controller.requestMeeplePlacement(position, kind, companion));
        }

        @Override
        public void requestTowerAction(int x, int y, boolean meeple) {
            runForSeat(allowedSeat, management, () -> controller.requestTowerAction(x, y, meeple));
        }

        @Override
        public void requestBuyBack(int jailer, MeepleKind kind) {
            runForSeat(allowedSeat, management, () -> controller.requestBuyBack(jailer, kind));
        }

        @Override
        public void requestCaptureChoice(int x, int y, boolean onTower) {
            runForSeat(allowedSeat, management, () -> controller.requestCaptureChoice(x, y, onTower));
        }

        @Override
        public void requestSkip() {
            runForSeat(allowedSeat, management, controller::requestSkip);
        }

        @Override
        public void requestTilePlacement(int x, int y) {
            runForSeat(allowedSeat, management, () -> controller.requestTilePlacement(x, y));
        }

        @Override
        public void requestTileSelection(int index) {
            runForSeat(allowedSeat, management, () -> controller.requestTileSelection(index));
        }

        @Override
        public void requestTileRotation(RotationDirection direction) {
            runForSeat(allowedSeat, management, () -> controller.requestTileRotation(direction));
        }

        @Override
        public GameSettings getSettings() {
            if (!management) {
                throw new UnsupportedOperationException("A remote seat has no access to the game settings.");
            }
            return ControllerAdapter.this.getSettings();
        }
    }

}
