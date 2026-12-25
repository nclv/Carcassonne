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
import carcassonne.model.grid.CastleAndRoadPattern;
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
    private static final int PIG_POINTS_PER_CASTLE = 3;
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
        placeMeeple(position, kind, null);
    }

    @Override
    public void placeMeeple(GridDirection position, MeepleKind kind, MeepleKind companion) {
        if (!round.getActivePlayer().isComputerControlled()) {
            Tile tile = getTileSelection().getSelected();
            userInterface.resetMeeplePreview(tile.getGridSpot());
            placeMeeple(position, tile, kind, companion);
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

    private void placeMeeple(GridDirection position, Tile tile, MeepleKind kind, MeepleKind companion) {
        Player player = round.getActivePlayer();
        boolean companionFits = companion == null || tile.allowsCompanion(position, player, kind, companion);
        if (player.hasMeeple(kind) && tile.allowsPlacingMeeple(position, player, kind, settings) && companionFits) {
            tile.placeMeeple(player, position, kind, companion, settings);
            getRecorder().meeplePlaced(position, kind, companion);
            userInterface.showMeeple(tile, position, player);
            if (kind == MeepleKind.BARN) {
                scoreFarmersNextToBarns(List.of(grid.getSpot(tile.getGridSpot().getX(), tile.getGridSpot().getY()).createPattern(position)),
                        FARMER_POINTS_PER_CASTLE_AT_BARN);
            }
            updateScores();

            startNextTurn();
        } else if (!player.hasMeeple(kind)) {
            userInterface.showMessage(MessageType.WARNING, Messages.get("game.noSpecialMeeple"));
        } else if (!companionFits) {
            userInterface.showMessage(MessageType.WARNING, Messages.get("game.companionInvalid"));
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
        Collection<GridPattern> modified = inScoringOrder(grid.getModifiedPatterns(tile.getGridSpot()));
        List<WagonJump> wagonJumps = new ArrayList<>();
        boolean emblemCastleCompleted = false;
        scoreFarmersNextToBarns(modified, FARMER_POINTS_PER_CASTLE_AT_JOINED_BARN);
        for (GridPattern pattern : modified) {
            if (pattern.isComplete()) {
                completed.add(pattern);
                if (pattern instanceof CastleAndRoadPattern castle && castle.getType() == TerrainType.CASTLE) {
                    round.awardGoods(round.getActivePlayer(), castle.getGoods()); // the player who completes a city trades, whoever scores it
                    emblemCastleCompleted |= castle.getEmblemCount() > 0;
                }
                if (settings.isGoldMinesEnabled()) {
                    awardGold(pattern); // before the disbursal, which forgets who has the majority
                }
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
        if (emblemCastleCompleted) {
            scorePigs();
        }
        if (settings.isKingAndRobber()) {
            round.getKingAndRobber().patternsCompleted(completed, round.getActivePlayer());
            updateScores(); // the tokens may have moved
        }
    }

    // A completed feature gives the gold ingots on its tiles to the players with the majority on it.
    private void awardGold(GridPattern pattern) {
        for (Tile tile : round.awardGold(pattern.getTiles(), pattern.getDominantPlayers())) {
            userInterface.showGold(tile, 0);
        }
    }

    // The ingots of a tile that belongs to several features that are completed together go to the one that is scored first.
    // The rules let the active player choose, here the features of the active player go first, then the larger ones. The
    // order
    // does not depend on the memory layout, so that a replay scores the same.
    private Collection<GridPattern> inScoringOrder(Collection<GridPattern> patterns) {
        if (!settings.isGoldMinesEnabled()) {
            return patterns;
        }
        Player active = round.getActivePlayer();
        Comparator<GridPattern> order = Comparator.comparing((GridPattern it) -> !it.getDominantPlayers().contains(active))
                .thenComparing(it -> it.getType().ordinal()).thenComparing(StateManning::positions);
        return patterns.stream().sorted(order).toList();
    }

    // the tiles of a pattern as text, so that patterns on the same tiles still have an order
    private static String positions(GridPattern pattern) {
        return pattern.getTiles().stream().map(it -> "%03d,%03d".formatted(it.getGridSpot().getY(), it.getGridSpot().getX())).sorted()
                .collect(java.util.stream.Collectors.joining(";"));
    }

    // A castle with an emblem was completed: every pig scores 3 points per completed castle next to its field, starting
    // with the
    // active player, and returns to its owner. The farmer stays.
    private void scorePigs() {
        int players = round.getPlayerCount();
        int first = round.getActivePlayer().getNumber();
        for (int turn = 0; turn < players; turn++) {
            Player player = round.getPlayer((first + turn) % players);
            for (Meeple farmer : player.getPlacedMeeples()) {
                Meeple pig = farmer.getCompanion();
                if (pig != null && pig.getKind() == MeepleKind.PIG) {
                    GridSpot spot = farmer.getLocation();
                    GridPattern field = grid.getSpot(spot.getX(), spot.getY()).createPattern(farmer.getPosition());
                    player.addPoints(PIG_POINTS_PER_CASTLE * ((FieldsPattern) field).getCastleCount(), TerrainType.FIELDS);
                    farmer.detachCompanion();
                    player.returnMeeple(pig);
                    userInterface.showMeeple(spot.getTile(), farmer.getPosition(), player);
                    updateScores();
                }
            }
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
                placeMeeple(move.getMeeplePosition(), tile, kind, kind == move.getMeepleKind() ? move.getCompanion() : null);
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
