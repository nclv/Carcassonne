package carcassonne.control.state;

import java.util.ArrayList;
import java.util.List;

import carcassonne.control.GameUserInterface;
import carcassonne.control.MessageType;
import carcassonne.model.Meeple;
import carcassonne.model.Player;
import carcassonne.model.ai.AbstractCarcassonneMove;
import carcassonne.model.ai.ArtificialIntelligence;
import carcassonne.model.grid.GridDirection;
import carcassonne.model.grid.GridPattern;
import carcassonne.model.grid.GridSpot;
import carcassonne.model.tile.Tile;
import carcassonne.settings.GameSettings;
import carcassonne.util.Messages;

/**
 * The specific state when a Meeple can be placed.
 * @author Timur Saglam
 */
public class StateManning extends AbstractGameState {
    private final boolean[] noMeeplesNotification;
    private Tile takenOverTile; // the tile of a human whose turn the computer finishes, which the computer has no move for

    /**
     * Constructor of the state.
     * @param stateMachine is the state machine managing this state.
     * @param settings are the game settings.
     * @param userInterface is the user interface that presents the game.
     * @param playerAI is the current AI strategy.
     */
    public StateManning(StateMachine stateMachine, GameSettings settings, GameUserInterface userInterface, ArtificialIntelligence playerAI) {
        super(stateMachine, settings, userInterface, playerAI);
        noMeeplesNotification = new boolean[GameSettings.MAXIMAL_PLAYERS]; // stores whether a player was already notified about a lack of meeples
    }

    @Override
    public void abortGame() {
        processGridPatterns();
        changeState(StateGameOver.class);
    }

    @Override
    public void newRound(int playerCount) {
        userInterface.showMessage(MessageType.WARNING, Messages.get("game.abortFirstNew"));
    }

    @Override
    public void placeMeeple(GridDirection position) {
        placeMeeple(position, false);
    }

    @Override
    public void placeMeeple(GridDirection position, boolean large) {
        if (!round.getActivePlayer().isComputerControlled()) {
            Tile tile = getTileSelection().getSelected();
            userInterface.resetMeeplePreview(tile.getGridSpot());
            placeMeeple(position, tile, large);
        }
    }

    @Override
    public void placeTile(int x, int y) {
        // do nothing.
    }

    @Override
    public void takeOverWithComputer(int playerNumber) {
        boolean waiting = isTurnOf(playerNumber) && !round.getActivePlayer().isComputerControlled();
        if (waiting) {
            takenOverTile = getTileSelection().getSelected();
        }
        super.takeOverWithComputer(playerNumber);
        if (waiting) {
            skipPlacingMeeple(); // the human who was asked for a meeple is gone: the turn ends without one
        }
    }

    @Override
    protected Tile getSelectedTile() {
        return takenOverTile != null ? takenOverTile : super.getSelectedTile();
    }

    @Override
    public void skip() {
        if (!round.getActivePlayer().isComputerControlled()) {
            skipPlacingMeeple();
        }
    }

    private void placeMeeple(GridDirection position, Tile tile, boolean large) {
        Player player = round.getActivePlayer();
        boolean available = large ? player.hasLargeMeeple() : player.hasFreeMeeples();
        if (available && tile.allowsPlacingMeeple(position, player, settings)) {
            tile.placeMeeple(player, position, large, settings);
            getRecorder().meeplePlaced(position, large);
            userInterface.showMeeple(tile, position, player);
            updateScores();

            startNextTurn();
        } else if (large && !player.hasLargeMeeple()) {
            userInterface.showMessage(MessageType.WARNING, Messages.get("game.noLargeMeeple"));
        } else {
            userInterface.showMessage(MessageType.WARNING, Messages.get("game.meepleOccupied"));
        }
    }

    private void skipPlacingMeeple() {
        if (!round.getActivePlayer().isComputerControlled()) {
            Tile tile = getTileSelection().getSelected();
            userInterface.resetMeeplePreview(tile.getGridSpot());
        }
        startNextTurn();
    }

    // gives the players the points they earned.
    private void processGridPatterns() {
        Tile tile = getSelectedTile();
        List<GridPattern> completed = new ArrayList<>();
        for (GridPattern pattern : grid.getModifiedPatterns(tile.getGridSpot())) {
            if (pattern.isComplete()) {
                completed.add(pattern);
                for (Meeple meeple : pattern.getMeepleList()) {
                    GridSpot spot = meeple.getLocation();
                    userInterface.removeMeeple(spot.getX(), spot.getY());
                }
                pattern.disburse(settings.getSplitPatternScore());
                updateScores();
            }
        }
        if (settings.isKingAndRobber()) {
            round.getKingAndRobber().patternsCompleted(completed, round.getActivePlayer());
        }
    }

    // starts the next turn and changes the state to state placing.
    private void startNextTurn() {
        getRecorder().turnEnded();
        processGridPatterns();
        takenOverTile = null;
        if (round.isOver()) {
            changeState(StateGameOver.class);
        } else {
            round.nextTurn();
            userInterface.setActivePlayer(round.getActivePlayer());
            changeState(StatePlacing.class);
        }
    }

    private void placeMeepleWithAI() {
        AbstractCarcassonneMove move = playerAI.getCurrentMove().orElseThrow(() -> new IllegalStateException(NO_MOVE));
        if (move.involvesMeeplePlacement()) {
            boolean large = move.isLargeMeeple() || !move.getActingPlayer().hasFreeMeeples(); // the large one is the last meeple left
            placeMeeple(move.getMeeplePosition(), move.getOriginalTile(), large);
        } else {
            skipPlacingMeeple();
        }
    }

    @Override
    protected void entry() {
        Player player = round.getActivePlayer();
        Tile selectedTile = getSelectedTile();
        if (player.canPlaceMeeple()) {
            noMeeplesNotification[player.getNumber()] = false; // resets out of meeple message!
            if (player.isComputerControlled()) {
                placeMeepleWithAI();
            } else {
                userInterface.showMeeplePreview(selectedTile, player);
                userInterface.showMeepleSelection(selectedTile, player);
            }
        } else {
            if (!noMeeplesNotification[player.getNumber()] && !player.isComputerControlled()) { // Only warn player once until he regains meeples
                userInterface.showMessage(MessageType.INFO, Messages.get("game.noMeeples"));
                noMeeplesNotification[player.getNumber()] = true;
            }
            startNextTurn();
        }
    }

    @Override
    protected void exit() {
        userInterface.hideMeepleSelection();
    }
}
