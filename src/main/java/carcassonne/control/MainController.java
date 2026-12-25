package carcassonne.control;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.function.BooleanSupplier;
import java.util.function.IntPredicate;
import java.util.stream.IntStream;

import carcassonne.control.replay.GameAutoSave;
import carcassonne.control.replay.GameRecord;
import carcassonne.control.replay.GameReplay;
import carcassonne.control.replay.ReplayAI;
import carcassonne.control.state.AbstractGameState;
import carcassonne.control.state.StateGameOver;
import carcassonne.control.state.StateGold;
import carcassonne.control.state.StateMachine;
import carcassonne.control.state.StateManning;
import carcassonne.control.state.StatePlacing;
import carcassonne.control.state.StateWagon;
import carcassonne.model.MeepleKind;
import carcassonne.model.ai.RuleBasedAI;
import carcassonne.model.ai.SwitchingAI;
import carcassonne.model.grid.GridDirection;
import carcassonne.model.terrain.RotationDirection;
import carcassonne.settings.GameSettings;
import carcassonne.util.Messages;

/**
 * Central class of the game logic. Receives requests from a user interface and controls the game through the state
 * machine, which reports back to the user interface through the {@link GameUserInterface}. The controller does not know
 * which user interface is used: it is created first, then a user interface is built around its {@link #getFacade()
 * facade}, and finally that user interface is {@link #connect(GameUserInterface) connected}.
 * @author Timur Saglam
 */
public class MainController implements ControllerFacade {
    private static final String NOT_CONNECTED = "No user interface is connected to the game controller.";
    private final GameSettings settings;
    private final ControllerAdapter facade;
    private StateMachine stateMachine;
    private SwitchingAI playerAI;
    private GameUserInterface userInterface;
    private GameAutoSave autoSave;
    private volatile boolean replaying;

    /**
     * Creates the game controller.
     * @param settings are the game settings.
     */
    public MainController(GameSettings settings) {
        this.settings = settings;
        facade = new ControllerAdapter(this, this::reportError);
    }

    /**
     * Connects the user interface that presents the game. Must be called once before any request.
     * @param userInterface is the user interface.
     */
    public void connect(GameUserInterface userInterface) {
        if (this.userInterface != null) {
            throw new IllegalStateException("A user interface is already connected to the game controller.");
        }
        this.userInterface = userInterface;
        playerAI = new SwitchingAI(new RuleBasedAI(settings)); // the AI is replaced while a recorded game is replayed
        stateMachine = new StateMachine(userInterface, playerAI, settings);
    }

    /**
     * Returns the facade for user interfaces. It runs all requests on the game logic thread, so it may be called from any
     * thread, e.g. from the event dispatch thread of a Swing user interface.
     * @return the thread-safe controller facade.
     */
    public ControllerFacade getFacade() {
        return facade;
    }

    /**
     * Returns the view for the user interface of the host in a game with remote seats. It runs on the game logic thread
     * like {@link #getFacade()}, but ignores the requests that come in the turn of a remote seat.
     * @param remoteSeat tells which seats are controlled by a remote user interface.
     * @return the view of the host.
     */
    public ControllerFacade getLocalSeatsFacade(IntPredicate remoteSeat) {
        return facade.forLocalSeats(remoteSeat);
    }

    /**
     * Returns the view for one remote seat. Its requests only take effect in the turn of that seat, and it cannot manage
     * the game or read the settings.
     * @param seat is the number of the player of the seat.
     * @return the view of the seat.
     */
    public ControllerFacade getRemoteSeatFacade(int seat) {
        return facade.forRemoteSeat(seat);
    }

    /**
     * Getter for the {@link GameSettings}, which grants access to the games settings.
     * @return the {@link GameSettings} instance.
     */
    @Override
    public GameSettings getSettings() {
        return settings;
    }

    /**
     * Requests to abort the round.
     */
    @Override
    public void requestAbortGame() {
        stateMachine().getCurrentState().abortGame();
        stateMachine().setAbortRequested(false);
    }

    /**
     * Signals that an abort request was scheduled. This request wait too long during AI vs. AI gameplay, thus this method
     * requests the state machine to abort on the next state change. This method should not be queued on the state machine
     * thread.
     */
    public void requestAsynchronousAbort() {
        stateMachine().setAbortRequested(true);
    }

    /**
     * Method for the view to call if a user places a meeple on a tile on the grid.
     * @param position is the position the user wants to place on.
     */
    @Override
    public void requestMeeplePlacement(GridDirection position, MeepleKind kind, MeepleKind companion) {
        stateMachine().getCurrentState().placeMeeple(position, kind, companion);
    }

    @Override
    public void requestTowerAction(int x, int y, boolean meeple) {
        stateMachine().getCurrentState().placeTower(x, y, meeple);
    }

    @Override
    public void requestBuyBack(int jailer, MeepleKind kind) {
        stateMachine().getCurrentState().buyBack(jailer, kind);
    }

    @Override
    public void requestCaptureChoice(int x, int y, boolean onTower) {
        stateMachine().getCurrentState().chooseCapture(x, y, onTower);
    }

    /**
     * Requests to start a new round with a specific amount of players.
     */
    @Override
    public void requestNewRound() {
        stateMachine().getCurrentState().newRound(settings.getNumberOfPlayers());
    }

    /**
     * Writes the record of the current or the last game to a file.
     * @param file is the file to write.
     */
    @Override
    public void requestSaveGameRecord(Path file) {
        Optional<GameRecord> record = stateMachine().getRecorder().getRecord();
        if (record.isEmpty()) {
            userInterface.showMessage(MessageType.INFO, Messages.get("game.noRecord"));
            return;
        }
        try {
            Files.writeString(file, record.get().toText(), StandardCharsets.UTF_8);
        } catch (IOException exception) {
            userInterface.showMessage(MessageType.ERROR, Messages.format("game.saveFailed", file.getFileName(), exception.getMessage()));
        }
    }

    /**
     * Plays a recorded game again with the settings and the user interface of this controller. The settings of the record
     * are used while it is played and restored afterwards. If the record ends before the game is over, or a recorded
     * decision is not legal, the game is aborted and the user is told.
     * @param file is the file with the game record.
     */
    @Override
    public void requestReplayGameRecord(Path file) {
        GameRecord record;
        try {
            record = GameRecord.parse(Files.readString(file, StandardCharsets.UTF_8));
        } catch (IOException | IllegalArgumentException exception) {
            userInterface.showMessage(MessageType.ERROR, Messages.format("game.readFailed", file.getFileName(), exception.getMessage()));
            return;
        }
        AbstractGameState state = stateMachine().getCurrentState();
        if (state instanceof StatePlacing || state instanceof StateGold || state instanceof StateManning || state instanceof StateWagon) {
            userInterface.showMessage(MessageType.WARNING, Messages.get("game.abortFirstReplay"));
            return;
        }
        Runnable restoreSettings = GameReplay.applyTemporarily(record, settings);
        playerAI.use(new ReplayAI(settings, record));
        replaying = true;
        String problem = null;
        try {
            try {
                state.newRound(record.playerCount());
            } catch (ReplayAI.ReplayFinishedException _) {
                problem = record.aborted() ? null : Messages.get("game.recordEnds");
            } catch (IllegalStateException exception) {
                problem = Messages.format("game.recordRules", exception.getMessage());
            }
            if (!(stateMachine().getCurrentState() instanceof StateGameOver)) {
                stateMachine().getCurrentState().abortGame(); // scores the open patterns with the rules of the record
            }
        } finally {
            replaying = false;
            playerAI.useDefault();
            restoreSettings.run();
            stateMachine().setAbortRequested(false);
        }
        if (problem != null) {
            userInterface.showMessage(MessageType.WARNING, problem);
        }
    }

    /**
     * Method for the view to call if the user wants to skip a round.
     */
    @Override
    public void requestSkip() {
        stateMachine().getCurrentState().skip();
    }

    /**
     * Method for the view to call if a user places a tile.
     * @param x is the x coordinate.
     * @param y is the y coordinate.
     */
    @Override
    public void requestTilePlacement(int x, int y) {
        stateMachine().getCurrentState().placeTile(x, y);
    }

    /**
     * Method for the view to call if a user selects one of their tiles.
     * @param index is the index of the tile to select.
     */
    @Override
    public void requestTileSelection(int index) {
        stateMachine().getCurrentState().selectTile(index);
    }

    /**
     * Method for the view to call if a user rotates the selected tile.
     * @param direction is the direction to rotate in.
     */
    @Override
    public void requestTileRotation(RotationDirection direction) {
        stateMachine().getCurrentState().rotateTile(direction);
    }

    /**
     * Tells whose turn it is. Must be called on the game logic thread, as the answer changes with every state change.
     * @return the number of the player who places a tile or a meeple, empty if no turn is being played.
     */
    OptionalInt getActiveSeat() {
        AbstractGameState state = stateMachine().getCurrentState();
        if (state instanceof StatePlacing || state instanceof StateGold || state instanceof StateManning || state instanceof StateWagon) {
            return state.getActivePlayerNumber();
        }
        return OptionalInt.empty();
    }

    /**
     * Lets the computer play a seat for the rest of the round, because its remote player left. The request runs on the game
     * logic thread, so it may be called from any thread. If it is the turn of that seat, the computer plays it at once.
     * @param seat is the number of the player of the seat.
     */
    public void takeOverSeat(int seat) {
        facade.takeOverWithComputer(seat);
    }

    // runs on the game logic thread
    void applyTakeOver(int seat) {
        stateMachine().getCurrentState().takeOverWithComputer(seat);
    }

    /**
     * Brings a remote player who comes back up to date and gives the seat back to that player from the next turn on. Until
     * then the computer goes on playing it. The request runs on the game logic thread, so no event of the game falls
     * between the report of the situation and the start of the live events.
     * @param seat is the number of the player of the seat.
     * @param snapshot receives a report of the situation of the game.
     * @param attach is called right after the report and connects the live events. It tells whether that worked, which it
     * does not if the player is gone again, and then the seat stays with the computer.
     */
    public void returnSeat(int seat, GameUserInterface snapshot, BooleanSupplier attach) {
        facade.returnSeat(seat, snapshot, attach);
    }

    // runs on the game logic thread
    void applyReturn(int seat, GameUserInterface snapshot, BooleanSupplier attach) {
        AbstractGameState state = stateMachine().getCurrentState();
        state.describeTo(snapshot);
        if (attach.getAsBoolean()) {
            state.handBackToHuman(seat);
        }
    }

    private StateMachine stateMachine() {
        if (stateMachine == null) {
            throw new IllegalStateException(NOT_CONNECTED);
        }
        return stateMachine;
    }

    /**
     * Saves the record of every game with a human player when it ends, when a request fails and when the program ends in
     * the middle of a game, unless the user switched this off. Must be called after {@link #connect(GameUserInterface)}.
     * @param saver writes the records.
     */
    public void enableAutoSave(GameAutoSave saver) {
        autoSave = saver;
        stateMachine().getRecorder().setFinishListener(record -> saveGame(record, record.aborted() ? "aborted" : "finished"));
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            if (stateMachine.getRecorder().getRecord().filter(it -> it.scores().isEmpty() && !it.aborted()).isPresent()) {
                saveCurrentGame("interrupted");
            }
        }));
    }

    private void saveCurrentGame(String reason) {
        if (stateMachine != null) {
            stateMachine.getRecorder().getRecord().ifPresent(record -> saveGame(record, reason));
        }
    }

    private void saveGame(GameRecord record, String reason) {
        boolean human = IntStream.range(0, record.playerCount()).anyMatch(it -> !settings.isPlayerComputerControlled(it));
        if (autoSave != null && !replaying && human && !record.decisions().isEmpty() && GameAutoSave.isEnabled()) {
            autoSave.save(record, reason);
        }
    }

    private void reportError(String message) {
        saveCurrentGame("error");
        if (userInterface == null) {
            System.err.println(message);
        } else {
            userInterface.showMessage(MessageType.ERROR, message);
        }
    }
}
