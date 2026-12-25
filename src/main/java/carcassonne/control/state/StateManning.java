package carcassonne.control.state;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

import carcassonne.control.GameUserInterface;
import carcassonne.control.MessageType;
import carcassonne.model.Meeple;
import carcassonne.model.MeepleKind;
import carcassonne.model.Player;
import carcassonne.model.Tower;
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
    private static final int MAXIMAL_PERMUTED_PATTERNS = 6;
    private final boolean[] noMeeplesNotification;
    private Tile takenOverTile; // the tile of a human whose turn the computer finishes, which the computer has no move for
    private boolean capturing; // a floor was built and the player chooses the meeple it captures
    private List<Tower.Capture> captures = List.of();
    private Tile placedTile; // the tile of the turn while the player chooses a capture
    private List<Tile> previousTiles = List.of();
    private int previousIndex;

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
        if (!round.getActivePlayer().isComputerControlled() && !capturing) {
            Tile tile = getTileSelection().getSelected();
            userInterface.resetMeeplePreview(tile.getGridSpot());
            placeMeeple(position, tile, kind, companion);
        }
    }

    @Override
    public void placeTile(int x, int y) {
        if (capturing && !round.getActivePlayer().isComputerControlled()) {
            Tower.Capture chosen = captureAt(x, y, false);
            if (chosen != null) {
                finishCapture(chosen);
            }
        }
    }

    @Override
    public void selectTile(int index) {
        if (capturing && !round.getActivePlayer().isComputerControlled() && index >= 0 && index < getTileSelection().getTiles().size()) {
            GridSpot spot = getTileSelection().getTiles().get(index).getGridSpot();
            finishCapture(captureAt(spot.getX(), spot.getY(), false));
        }
    }

    @Override
    public void placeTower(int x, int y, boolean meeple) {
        Player player = round.getActivePlayer();
        if (capturing || player.isComputerControlled() || !settings.isTowerEnabled()) {
            return;
        }
        Tile tile = x >= 0 && y >= 0 && x < grid.getWidth() && y < grid.getHeight() && grid.getSpot(x, y).isOccupied() ? grid.getSpot(x, y).getTile()
                : null;
        if (meeple) {
            MeepleKind kind = towerMeepleKind(player);
            if (tile == null || !tile.isTowerOpen() || tile.getTowerFloors() == 0) {
                userInterface.showMessage(MessageType.WARNING, Messages.get("game.towerMeepleInvalid"));
            } else if (kind == null) {
                userInterface.showMessage(MessageType.WARNING, Messages.get("game.noTowerMeeple"));
            } else {
                closeTower(tile, kind);
            }
        } else if (tile == null || !tile.isTowerOpen()) {
            userInterface.showMessage(MessageType.WARNING, Messages.get("game.towerFloorInvalid"));
        } else if (player.getTowerFloors() == 0) {
            userInterface.showMessage(MessageType.WARNING, Messages.get("game.noTowerFloor"));
        } else {
            buildFloor(tile);
        }
    }

    @Override
    protected boolean buyBackAllowed() {
        return settings.isTowerEnabled() && !capturing && !round.getActivePlayer().isComputerControlled();
    }

    @Override
    public void takeOverWithComputer(int playerNumber) {
        boolean waiting = isTurnOf(playerNumber) && !round.getActivePlayer().isComputerControlled();
        if (waiting) {
            takenOverTile = capturing ? placedTile : getTileSelection().getSelected();
        }
        super.takeOverWithComputer(playerNumber);
        if (waiting && capturing) {
            finishCapture(playerAI.chooseCapture(round.getActivePlayer(), grid, captures).orElse(null)); // the human who captures is gone
        } else if (waiting) {
            skipPlacingMeeple(); // the human who was asked for a meeple is gone: the turn ends without one
        }
    }

    @Override
    protected Tile getSelectedTile() {
        return takenOverTile != null ? takenOverTile : super.getSelectedTile();
    }

    @Override
    public void skip() {
        if (capturing && !round.getActivePlayer().isComputerControlled()) {
            finishCapture(null);
        } else if (!round.getActivePlayer().isComputerControlled()) {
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

    // a tower action is possible if a floor can be built and the player has one left, or a meeple can close a tower
    private boolean towerActionPossible(Player player) {
        if (!settings.isTowerEnabled()) {
            return false;
        }
        boolean canBuild = player.getTowerFloors() > 0 && !Tower.floorTargets(grid).isEmpty();
        return canBuild || towerMeepleKind(player) != null && !Tower.meepleTargets(grid).isEmpty();
    }

    // only followers stand on towers: the standard one, and the large one when no standard one is left
    private static MeepleKind towerMeepleKind(Player player) {
        if (player.hasMeeple(MeepleKind.STANDARD)) {
            return MeepleKind.STANDARD;
        }
        return player.hasMeeple(MeepleKind.LARGE) ? MeepleKind.LARGE : null;
    }

    private void resetPreview() {
        if (!round.getActivePlayer().isComputerControlled()) {
            userInterface.resetMeeplePreview(getTileSelection().getSelected().getGridSpot());
        }
    }

    // the computer plays the tower action of its AI, if it has one, instead of placing a meeple
    private boolean towerWithAI(Player player) {
        Optional<Tower.Action> action = playerAI.chooseTowerAction(player, grid);
        if (action.isEmpty()) {
            return false;
        }
        Tile tile = grid.getSpot(action.get().x(), action.get().y()).getTile();
        if (action.get().meeple()) {
            MeepleKind kind = towerMeepleKind(player);
            if (tile == null || kind == null || !tile.isTowerOpen() || tile.getTowerFloors() == 0) {
                throw new IllegalStateException("No meeple can stand on the tower at " + action.get());
            }
            closeTower(tile, kind);
        } else {
            if (tile == null || !tile.isTowerOpen() || player.getTowerFloors() == 0) {
                throw new IllegalStateException("No floor can be built at " + action.get());
            }
            buildFloor(tile);
        }
        return true;
    }

    // puts a meeple on a tower instead of a feature, which ends the turn
    private void closeTower(Tile tile, MeepleKind kind) {
        Player player = round.getActivePlayer();
        tile.placeTowerMeeple(player.getMeeple(kind));
        getRecorder().towerMeeplePlaced(tile.getGridSpot().getX(), tile.getGridSpot().getY(), kind);
        resetPreview();
        userInterface.showTower(tile);
        updateScores();
        startNextTurn();
    }

    // builds a floor instead of placing a meeple, then the player may capture a meeple in reach, which ends the turn
    private void buildFloor(Tile tile) {
        Player player = round.getActivePlayer();
        player.takeTowerFloor();
        tile.addTowerFloor();
        getRecorder().towerFloorBuilt(tile.getGridSpot().getX(), tile.getGridSpot().getY());
        resetPreview();
        userInterface.showTower(tile);
        updateScores();
        captures = Tower.captureTargets(grid, tile);
        if (captures.isEmpty()) {
            startNextTurn();
        } else if (player.isComputerControlled()) {
            finishCapture(playerAI.chooseCapture(player, grid, captures).orElse(null));
        } else {
            askCapture(player);
        }
    }

    // a human clicks the tile with the meeple on the grid or in the tile selection, or skips the capture
    private void askCapture(Player player) {
        List<Tile> tiles = captures.stream().map(it -> grid.getSpot(it.x(), it.y()).getTile()).distinct().toList();
        placedTile = getTileSelection().getSelected();
        previousTiles = getTileSelection().getTiles();
        previousIndex = getTileSelection().getSelectedIndex();
        capturing = true;
        userInterface.hideMeepleSelection();
        userInterface.showMessage(MessageType.INFO, Messages.get("game.captureTarget"));
        getTileSelection().reset(tiles.subList(0, Math.min(tiles.size(), GameSettings.MAXIMAL_TILES_ON_HAND)));
        userInterface.showTileSelection(player, getTileSelection().getTiles(), 0);
    }

    private void finishCapture(Tower.Capture chosen) {
        if (chosen != null && !captures.contains(chosen)) {
            throw new IllegalStateException("The tower cannot capture " + chosen);
        }
        if (capturing) {
            capturing = false;
            userInterface.hideTileSelection();
            getTileSelection().reset(previousTiles);
            getTileSelection().select(previousIndex);
        }
        getRecorder().towerCaptured(chosen);
        if (chosen != null) {
            Tile tile = grid.getSpot(chosen.x(), chosen.y()).getTile();
            Tower.capture(grid, chosen, round.getActivePlayer());
            userInterface.showCapture(tile, chosen.onTower(), round.getActivePlayer());
            updateScores();
        }
        startNextTurn();
    }

    // a tile can hold two meeples, one on a feature and one on the tower: a plain click takes the one on the feature
    private Tower.Capture captureAt(int x, int y, boolean onTower) {
        Tower.Capture wanted = new Tower.Capture(x, y, onTower);
        if (captures.contains(wanted)) {
            return wanted;
        }
        Tower.Capture other = new Tower.Capture(x, y, !onTower);
        return !onTower && captures.contains(other) ? other : null;
    }

    @Override
    public void chooseCapture(int x, int y, boolean onTower) {
        if (capturing && !round.getActivePlayer().isComputerControlled()) {
            Tower.Capture chosen = captures.contains(new Tower.Capture(x, y, onTower)) ? new Tower.Capture(x, y, onTower) : null;
            if (chosen != null) {
                finishCapture(chosen);
            }
        }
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
    // The rules let the active player choose: the order that gives the active player the most ingots is taken, and among
    // equal orders the features of the active player go first, then the smaller types, so that a replay scores the same.
    private Collection<GridPattern> inScoringOrder(Collection<GridPattern> patterns) {
        if (!settings.isGoldMinesEnabled()) {
            return patterns;
        }
        Player active = round.getActivePlayer();
        Comparator<GridPattern> order = Comparator.comparing((GridPattern it) -> !it.getDominantPlayers().contains(active))
                .thenComparing(it -> it.getType().ordinal()).thenComparing(StateManning::positions);
        List<GridPattern> sorted = patterns.stream().sorted(order).toList();
        List<GridPattern> withGold = sorted.stream().filter(
                it -> it.isComplete() && !it.getDominantPlayers().isEmpty() && it.getTiles().stream().anyMatch(tile -> tile.getGoldIngots() > 0))
                .toList();
        if (withGold.size() < 2 || withGold.size() > MAXIMAL_PERMUTED_PATTERNS) {
            return sorted;
        }
        List<GridPattern> best = withGold;
        int bestIngots = ingotsOfActivePlayer(withGold, active);
        for (List<GridPattern> candidate : permutations(withGold)) {
            int ingots = ingotsOfActivePlayer(candidate, active);
            if (ingots > bestIngots) {
                best = candidate;
                bestIngots = ingots;
            }
        }
        List<GridPattern> chosen = best;
        List<GridPattern> result = new ArrayList<>(chosen);
        sorted.stream().filter(it -> !chosen.contains(it)).forEach(result::add);
        return result;
    }

    // the ingots that the active player would get if the features were scored in this order
    private static int ingotsOfActivePlayer(List<GridPattern> order, Player active) {
        Set<Tile> claimed = new HashSet<>();
        int mine = 0;
        for (GridPattern pattern : order) {
            List<Player> owners = pattern.getDominantPlayers().stream().toList();
            int total = 0;
            for (Tile tile : pattern.getTiles()) {
                if (claimed.add(tile)) {
                    total += tile.getGoldIngots();
                }
            }
            if (owners.contains(active)) {
                mine += (total + owners.size() - 1) / owners.size(); // the active player takes the first piece
            }
        }
        return mine;
    }

    private static List<List<GridPattern>> permutations(List<GridPattern> patterns) {
        if (patterns.size() <= 1) {
            return List.of(patterns);
        }
        List<List<GridPattern>> all = new ArrayList<>();
        for (int index = 0; index < patterns.size(); index++) {
            List<GridPattern> rest = new ArrayList<>(patterns);
            GridPattern first = rest.remove(index);
            for (List<GridPattern> tail : permutations(rest)) {
                List<GridPattern> permutation = new ArrayList<>();
                permutation.add(first);
                permutation.addAll(tail);
                all.add(permutation);
            }
        }
        return all;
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
        capturing = false;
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
        Player active = round.getActivePlayer();
        if (settings.isTowerEnabled() && towerWithAI(active)) {
            return;
        }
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
        if (player.canPlaceMeeple() || towerActionPossible(player)) {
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
