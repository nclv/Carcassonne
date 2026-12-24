package carcassonne.control.state;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

import carcassonne.control.GameUserInterface;
import carcassonne.control.MessageType;
import carcassonne.model.Meeple;
import carcassonne.model.MeepleKind;
import carcassonne.model.Player;
import carcassonne.model.WagonJump;
import carcassonne.model.ai.AbstractCarcassonneMove;
import carcassonne.model.ai.ArtificialIntelligence;
import carcassonne.model.grid.FieldsPattern;
import carcassonne.model.grid.GridDirection;
import carcassonne.model.grid.GridPattern;
import carcassonne.model.grid.GridSpot;
import carcassonne.model.terrain.TerrainType;
import carcassonne.model.tile.Tile;
import carcassonne.settings.GameSettings;
import carcassonne.util.Messages;

/**
 * The specific state when a Meeple can be placed.
 * @author Timur Saglam
 */
public class StateManning extends AbstractGameState {
    private static final int FARMER_POINTS_PER_CASTLE_AT_BARN = 3;
    private static final int FARMER_POINTS_PER_CASTLE_AT_JOINED_BARN = 1;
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
        placeMeeple(position, MeepleKind.STANDARD);
    }

    @Override
    public void placeMeeple(GridDirection position, MeepleKind kind) {
        if (!round.getActivePlayer().isComputerControlled()) {
            Tile tile = getTileSelection().getSelected();
            userInterface.resetMeeplePreview(tile.getGridSpot());
            placeMeeple(position, tile, kind);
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

    private void placeMeeple(GridDirection position, Tile tile, MeepleKind kind) {
        Player player = round.getActivePlayer();
        if (player.hasMeeple(kind) && tile.allowsPlacingMeeple(position, player, kind, settings)) {
            tile.placeMeeple(player, position, kind, settings);
            getRecorder().meeplePlaced(position, kind);
            userInterface.showMeeple(tile, position, player);
            if (kind == MeepleKind.BARN) {
                scoreFarmersNextToBarns(List.of(grid.getSpot(tile.getGridSpot().getX(), tile.getGridSpot().getY()).createPattern(position)),
                        FARMER_POINTS_PER_CASTLE_AT_BARN);
            }
            updateScores();

            startNextTurn();
        } else if (kind.isSpecial() && !player.hasMeeple(kind)) {
            userInterface.showMessage(MessageType.WARNING, Messages.get("game.noSpecialMeeple"));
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
        Collection<GridPattern> modified = grid.getModifiedPatterns(tile.getGridSpot());
        List<WagonJump> wagonJumps = new ArrayList<>();
        scoreFarmersNextToBarns(modified, FARMER_POINTS_PER_CASTLE_AT_JOINED_BARN);
        for (GridPattern pattern : modified) {
            if (pattern.isComplete()) {
                completed.add(pattern);
                for (Meeple meeple : pattern.getMeepleList()) {
                    GridSpot spot = meeple.getLocation();
                    userInterface.removeMeeple(spot.getX(), spot.getY());
                    if (meeple.getKind() == MeepleKind.WAGON) {
                        wagonJumps.add(new WagonJump(meeple.getOwner(), spot.getX(), spot.getY()));
                    }
                }
                pattern.disburse(settings.getSplitPatternScore());
                updateScores();
            }
        }
        int players = round.getPlayerCount();
        int first = round.getActivePlayer().getNumber();
        wagonJumps.sort(Comparator.comparingInt(it -> (it.owner().getNumber() - first + players) % players)); // clockwise from the active player
        round.addWagonJumps(wagonJumps);
        if (settings.isKingAndRobber()) {
            round.getKingAndRobber().patternsCompleted(completed, round.getActivePlayer());
        }
    }

    // Farmers on a field with a barn score it and leave: 3 points per castle when the barn comes, 1 when the fields join.
    private void scoreFarmersNextToBarns(Collection<GridPattern> patterns, int pointsPerCastle) {
        for (GridPattern pattern : patterns) {
            if (pattern instanceof FieldsPattern fields && fields.hasBarn() && !fields.getFarmers().isEmpty()) {
                int points = fields.getCastleCount() * pointsPerCastle;
                List<Player> winners = fields.getFarmerMajority();
                for (Player winner : winners) {
                    winner.addPoints(settings.getSplitPatternScore() ? (int) Math.ceil(points / (double) winners.size()) : points,
                            TerrainType.FIELDS);
                }
                for (Meeple farmer : fields.getFarmers()) {
                    GridSpot spot = farmer.getLocation();
                    userInterface.removeMeeple(spot.getX(), spot.getY());
                    spot.getTile().removeMeeple();
                }
                updateScores();
            }
        }
    }

    // starts the next turn and changes the state to state placing.
    private void startNextTurn() {
        getRecorder().turnEnded();
        processGridPatterns();
        takenOverTile = null;
        if (round.isOver()) {
            changeState(StateGameOver.class);
        } else if (round.hasWagonJumps()) {
            changeState(StateWagon.class);
        } else {
            round.nextTurn();
            userInterface.setActivePlayer(round.getActivePlayer());
            changeState(StatePlacing.class);
        }
    }

    private void placeMeepleWithAI() {
        AbstractCarcassonneMove move = playerAI.getCurrentMove().orElseThrow(() -> new IllegalStateException(NO_MOVE));
        if (move.involvesMeeplePlacement()) {
            Player player = move.getActingPlayer();
            Tile tile = move.getOriginalTile();
            MeepleKind kind = move.getMeepleKind();
            if (!player.hasMeeple(kind)) { // the special meeple is the last meeple left
                kind = Stream.of(MeepleKind.LARGE, MeepleKind.WAGON, MeepleKind.MAYOR)
                        .filter(it -> player.hasMeeple(it) && tile.allowsPlacingMeeple(move.getMeeplePosition(), player, it, settings)).findFirst()
                        .orElse(null);
            }
            if (kind == null) {
                skipPlacingMeeple();
            } else {
                placeMeeple(move.getMeeplePosition(), tile, kind);
            }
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
