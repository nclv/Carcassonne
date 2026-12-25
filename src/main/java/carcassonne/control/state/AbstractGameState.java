package carcassonne.control.state;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.OptionalInt;
import java.util.Random;
import java.util.Set;

import carcassonne.control.GameUserInterface;
import carcassonne.control.MessageType;
import carcassonne.control.replay.GameRecorder;
import carcassonne.model.MeepleKind;
import carcassonne.model.Player;
import carcassonne.model.Prisoner;
import carcassonne.model.Round;
import carcassonne.model.ai.ArtificialIntelligence;
import carcassonne.model.grid.Grid;
import carcassonne.model.grid.GridDirection;
import carcassonne.model.grid.GridSpot;
import carcassonne.model.terrain.RotationDirection;
import carcassonne.model.tile.Tile;
import carcassonne.model.tile.TileStack;
import carcassonne.settings.GameSettings;
import carcassonne.settings.RuleOption;
import carcassonne.util.Messages;

/**
 * Is the abstract state of the state machine.
 * @author Timur Saglam
 */
public abstract class AbstractGameState { // TODO (HIGH) [AI] separate human move states from AI moves?

    private final StateMachine stateMachine;
    protected final GameSettings settings;
    protected final GameUserInterface userInterface;
    protected Round round;
    protected TileStack tileStack;
    protected Grid grid;
    protected final ArtificialIntelligence playerAI;
    protected static final String NO_MOVE = "No AI move is available!";

    /**
     * Constructor of the abstract state, sets the controller from the parameter, registers the state at the controller and
     * calls the <code>entry()</code> method.
     * @param stateMachine is the state machine managing this state.
     * @param settings are the game settings.
     * @param userInterface is the user interface that presents the game.
     * @param playerAI is the current AI strategy.
     */
    protected AbstractGameState(StateMachine stateMachine, GameSettings settings, GameUserInterface userInterface, ArtificialIntelligence playerAI) {
        this.stateMachine = stateMachine;
        this.settings = settings;
        this.playerAI = playerAI;
        this.userInterface = userInterface;
    }

    /**
     * Starts new round with a specific amount of players.
     */
    public abstract void abortGame();

    /**
     * Starts new round with a specific amount of players.
     * @param playerCount sets the amount of players.
     */
    public abstract void newRound(int playerCount);

    /**
     * Method for the view to call if a user places a meeple on a tile.
     * @param position is the placement position.
     */
    public abstract void placeMeeple(GridDirection position);

    /**
     * Places a standard or the large meeple of the active player on the selected tile.
     * @param position is the position on the tile.
     * @param large is true to place the large meeple.
     */
    public void placeMeeple(GridDirection position, boolean large) {
        placeMeeple(position, large ? MeepleKind.LARGE : MeepleKind.STANDARD);
    }

    /**
     * Places a meeple of the active player on the selected tile.
     * @param position is the position on the tile.
     * @param kind is the kind of the meeple.
     */
    public void placeMeeple(GridDirection position, MeepleKind kind) {
        placeMeeple(position);
    }

    /**
     * Places a meeple of the active player on the selected tile and puts a builder or pig next to it.
     * @param position is the position on the tile.
     * @param kind is the kind of the meeple.
     * @param companion is the builder or the pig, or null for none.
     */
    public void placeMeeple(GridDirection position, MeepleKind kind, MeepleKind companion) {
        placeMeeple(position, kind);
    }

    /**
     * Method for the view to call if a user places a tile.
     * @param x is the x coordinate.
     * @param y is the y coordinate.
     */
    public abstract void placeTile(int x, int y);

    /**
     * Method for the view to call if a human player builds a floor on a tower or puts a meeple on it. Ignored by default.
     * @param x is the x coordinate of the tile with the tower or the foundation.
     * @param y is the y coordinate of the tile.
     * @param meeple is true to put a meeple on the tower, false to build a floor.
     */
    public void placeTower(int x, int y, boolean meeple) {
        // ignored unless the player may place a meeple
    }

    /**
     * Method for the view to call if the active human player chooses the meeple that a new floor captures. Ignored unless
     * the player is choosing.
     * @param x is the x coordinate of the tile with the meeple.
     * @param y is the y coordinate of the tile.
     * @param onTower is true for the meeple on the tower of the tile, false for the one on a feature.
     */
    public void chooseCapture(int x, int y, boolean onTower) {
        // ignored unless a meeple is being chosen
    }

    /**
     * Method for the view to call if the active human player wants to buy back a captured meeple. Ignored unless the player
     * is placing a tile or a meeple.
     * @param jailerNumber is the number of the player who holds the meeple.
     * @param kind is the kind of the meeple.
     */
    public void buyBack(int jailerNumber, MeepleKind kind) {
        if (!buyBackAllowed() || jailerNumber < 0 || jailerNumber >= round.getPlayerCount()) {
            return;
        }
        if (!buyBackNow(round.getPlayer(jailerNumber), kind)) {
            userInterface.showMessage(MessageType.WARNING, Messages.get("game.noRansom"));
        }
    }

    /**
     * Tells whether the active human player may buy back a meeple in this state.
     * @return false unless the state lets a player place a tile or a meeple.
     */
    protected boolean buyBackAllowed() {
        return false;
    }

    /**
     * Lets the active player pay the ransom for a meeple, once per turn, and reports it.
     * @param jailer is the player who holds the meeple.
     * @param kind is the kind of the meeple.
     * @return true if the meeple was bought back.
     */
    protected boolean buyBackNow(Player jailer, MeepleKind kind) {
        Player payer = round.getActivePlayer();
        if (!round.buyBack(jailer, kind)) {
            return false;
        }
        getRecorder().boughtBack(jailer.getNumber(), kind);
        userInterface.showRansom(payer, jailer, kind);
        updateScores();
        return true;
    }

    /**
     * Lets the AI buy back a meeple at the start of the turn of a computer player.
     * @param player is the active computer player.
     */
    protected void buyBackWithAI(Player player) {
        if (settings.isTowerEnabled()) {
            playerAI.chooseBuyBack(player, round).ifPresent(it -> buyBackNow(it.jailer(), it.kind()));
        }
    }

    /**
     * Method for the view to call if the user wants to skip a round.
     */
    public abstract void skip();

    /**
     * Method for the view to call if a human player selects one of their tiles. Ignored by default.
     * @param index is the index of the tile in the list given to {@link GameUserInterface#showTileSelection}.
     */
    public void selectTile(int index) {
        // ignored unless a tile is being chosen
    }

    /**
     * Method for the view to call if a human player rotates the selected tile. Ignored by default.
     * @param direction is the direction to rotate in.
     */
    public void rotateTile(RotationDirection direction) {
        // ignored unless a tile is being chosen
    }

    /**
     * Returns the number of the player whose turn it is. Only meaningful in the states where a turn is played.
     * @return the number of the active player, empty if no round was started yet.
     */
    public OptionalInt getActivePlayerNumber() {
        return round == null ? OptionalInt.empty() : OptionalInt.of(round.getActivePlayer().getNumber());
    }

    /**
     * Lets the computer play a player for the rest of the round, for example because a remote player left. The states that
     * wait for a human move play the turn of the player at once.
     * @param playerNumber is the number of the player.
     */
    public void takeOverWithComputer(int playerNumber) {
        if (round != null && playerNumber >= 0 && playerNumber < round.getPlayerCount()) {
            round.giveToComputer(playerNumber);
        }
    }

    /**
     * Lets a player who was taken over by the computer be played by the human again, from the next turn on. The computer
     * finishes the turn that is going on.
     * @param playerNumber is the number of the player.
     */
    public void handBackToHuman(int playerNumber) {
        if (round != null && playerNumber >= 0 && playerNumber < round.getPlayerCount()) {
            round.handBackAtNextTurn(playerNumber);
        }
    }

    /**
     * Reports the public situation of the round to a user interface that has not seen the game so far: the scoreboard, the
     * tiles in an order in which each one touches an earlier one, the free spots next to them, the meeples, the scores, the
     * stack size and whose turn it is. Nothing that a player keeps hidden is reported.
     * @param target is the user interface to bring up to date.
     */
    public void describeTo(GameUserInterface target) {
        if (round == null) {
            return;
        }
        target.rebuildScoreboard(round.getPlayerCount());
        Set<GridSpot> placed = new LinkedHashSet<>();
        Deque<GridSpot> queue = new ArrayDeque<>();
        queue.add(grid.getFoundation());
        while (!queue.isEmpty()) {
            GridSpot spot = queue.poll();
            if (spot.isOccupied() && placed.add(spot)) {
                target.showTile(spot.getTile(), spot.getX(), spot.getY());
                queue.addAll(grid.getNeighbors(spot, false, GridDirection.directNeighbors()));
            }
        }
        Set<GridSpot> free = new HashSet<>();
        for (GridSpot spot : placed) {
            for (GridSpot neighbor : grid.getNeighbors(spot, true, GridDirection.directNeighbors())) {
                if (neighbor.isFree() && free.add(neighbor)) {
                    target.highlightFreeSpot(neighbor.getX(), neighbor.getY());
                }
            }
        }
        for (GridSpot spot : placed) {
            if (spot.getTile().hasMeeple()) {
                target.showMeeple(spot.getTile(), spot.getTile().getMeeple().getPosition(), spot.getTile().getMeeple().getOwner());
            }
            if (spot.getTile().getGoldIngots() > 0) {
                target.showGold(spot.getTile(), spot.getTile().getGoldIngots());
            }
            if (spot.getTile().getTowerFloors() > 0) {
                target.showTower(spot.getTile());
            }
        }
        for (int seat = 0; seat < round.getPlayerCount(); seat++) {
            for (Prisoner prisoner : round.getPlayer(seat).getPrisoners()) {
                target.showPrisoner(round.getPlayer(seat), prisoner); // before the scores, which the receiver checks against its supply
            }
        }
        for (int seat = 0; seat < round.getPlayerCount(); seat++) {
            target.updateScore(round.getPlayer(seat)); // after the meeples, which the receiver counts
        }
        target.updateStackSize(tileStack.getSize());
        target.setActivePlayer(round.getActivePlayer());
    }

    /**
     * Tells whether it is the turn of a player.
     * @param playerNumber is the number of the player.
     * @return true if the player is the active player of a round.
     */
    protected boolean isTurnOf(int playerNumber) {
        return round != null && round.getActivePlayer().getNumber() == playerNumber;
    }

    /**
     * Updates the round and the grid object after a new round was started.
     * @param round sets the new round.
     * @param tileStack sets the tile stack.
     * @param grid sets the new grid.
     */
    public void updateState(Round round, TileStack tileStack, Grid grid) {
        this.round = round;
        this.grid = grid;
        this.tileStack = tileStack;
    }

    /**
     * Changes the state of the state machine to a new state.
     * @param stateType is the class of the target state.
     */
    protected void changeState(Class<? extends AbstractGameState> stateType) {
        stateMachine.changeState(stateType); // Encapsulated in a method, as concrete state do not know the state machine
    }

    /**
     * Returns the tile choice of human players, which all states share.
     * @return the tile selection.
     */
    protected TileSelection getTileSelection() {
        return stateMachine.getTileSelection();
    }

    /**
     * Returns the recorder that makes every game replayable.
     * @return the recorder.
     */
    protected GameRecorder getRecorder() {
        return stateMachine.getRecorder();
    }

    /**
     * Entry method of the state.
     */
    protected abstract void entry();

    /**
     * Exit method of the state.
     */
    protected abstract void exit();

    /**
     * Starts a new round for a specific number of players.
     * @param playerCount is the specific number of players.
     */
    protected void startNewRound(int playerCount) {
        Grid newGrid = new Grid(settings.getGridWidth(), settings.getGridHeight(), settings.isAllowingEnclaves(),
                settings.getTileDistribution().getFoundationType());
        newGrid.setLegacyInnsAndCathedrals(settings.isEnabled(RuleOption.LEGACY_INNS_AND_CATHEDRALS));
        long seed = settings.getTileStackSeed().orElseGet(() -> new Random().nextLong()); // always known, so the game can be replayed
        TileStack newTileStack = new TileStack(settings.getTileDistribution(), settings.getStackSizeMultiplier(), seed);
        getRecorder().startRound(settings, playerCount, seed);
        Round newRound = new Round(playerCount, newTileStack, newGrid, settings);
        stateMachine.updateStates(newRound, newTileStack, newGrid);
        updateScores();
        updateStackSize();
        if (settings.isGridSizeChanged()) {
            settings.setGridSizeChanged(false);
            userInterface.rebuildGrid();
        }
        GridSpot spot = grid.getFoundation(); // starting spot.
        userInterface.showTile(spot.getTile(), spot.getX(), spot.getY());
        highlightSurroundings(spot);
        for (int i = 0; i < round.getPlayerCount(); i++) {
            Player player = round.getPlayer(i);
            while (player.hasSpaceInHand() && !newTileStack.isEmpty()) {
                player.addTile(newTileStack.drawTile());
            }
        }
        userInterface.setActivePlayer(round.getActivePlayer());
        changeState(StatePlacing.class);
    }

    /**
     * Updates the round and the grid of every state after a new round has been started.
     */
    protected void updateScores() {
        for (int playerNumber = 0; playerNumber < round.getPlayerCount(); playerNumber++) {
            Player player = round.getPlayer(playerNumber);
            userInterface.updateScore(player);
        }
    }

    /**
     * Returns the selected tile of the player. It does not matter if the player is a computer player or not.
     * @return the selected tile, either by a human player or the AI.
     */
    protected Tile getSelectedTile() {
        if (round.getActivePlayer().isComputerControlled()) {
            return playerAI.getCurrentMove().orElseThrow(() -> new IllegalStateException(NO_MOVE)).getOriginalTile();
        }
        return getTileSelection().getSelected();
    }

    /**
     * Updates the label which displays the current stack size.
     */
    protected void updateStackSize() {
        userInterface.updateStackSize(tileStack.getSize());
    }

    /**
     * Highlights the surroundings of a {@link GridSpot} on the main view.
     * @param spot is the {@link GridSpot} that determines where to highlight.
     */
    protected void highlightSurroundings(GridSpot spot) {
        for (GridSpot neighbor : grid.getNeighbors(spot, true, GridDirection.directNeighbors())) {
            if (neighbor != null && neighbor.isFree()) {
                userInterface.highlightFreeSpot(neighbor.getX(), neighbor.getY());
            }
        }
    }
}
