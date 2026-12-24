package carcassonne.control.state;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;

import carcassonne.control.GameUserInterface;
import carcassonne.control.MessageType;
import carcassonne.model.MeepleKind;
import carcassonne.model.Player;
import carcassonne.model.WagonJump;
import carcassonne.model.ai.ArtificialIntelligence;
import carcassonne.model.grid.GridDirection;
import carcassonne.model.grid.WagonTarget;
import carcassonne.model.tile.Tile;
import carcassonne.settings.GameSettings;
import carcassonne.util.Messages;

/**
 * The state after a turn in which a wagon was returned because its feature was scored. Each owner of such a wagon, in
 * clockwise order starting with the active player, may move the wagon to an unoccupied, incomplete feature on the tile
 * it stood on or on one of the eight tiles around it. A human owner chooses one of those tiles, either from the list of
 * the tile selection or by clicking it on the grid, and then the position on it, or skips to keep the wagon.
 */
public class StateWagon extends AbstractGameState {
    private WagonJump current;
    private List<WagonTarget> targets = List.of();
    private Tile selected;
    private boolean choosing;

    /**
     * Constructor of the state.
     * @param stateMachine is the state machine managing this state.
     * @param settings are the game settings.
     * @param userInterface is the user interface that presents the game.
     * @param playerAI is the current AI strategy.
     */
    public StateWagon(StateMachine stateMachine, GameSettings settings, GameUserInterface userInterface, ArtificialIntelligence playerAI) {
        super(stateMachine, settings, userInterface, playerAI);
    }

    @Override
    public void abortGame() {
        changeState(StateGameOver.class);
    }

    @Override
    public void newRound(int playerCount) {
        userInterface.showMessage(MessageType.WARNING, Messages.get("game.abortFirstNew"));
    }

    @Override
    public void placeMeeple(GridDirection position) {
        placeMeeple(position, MeepleKind.WAGON);
    }

    @Override
    public void placeMeeple(GridDirection position, MeepleKind kind) {
        if (!choosing) {
            return;
        }
        Optional<WagonTarget> target = selected == null ? Optional.empty()
                : findTarget(selected.getGridSpot().getX(), selected.getGridSpot().getY(), position);
        if (target.isPresent()) {
            finishChoice(Optional.of(new WagonTarget(target.get().x(), target.get().y(), position)));
        } else {
            userInterface.showMessage(MessageType.WARNING, Messages.get("game.wagonTarget"));
        }
    }

    @Override
    public void placeTile(int x, int y) {
        if (choosing && targets.stream().anyMatch(it -> it.x() == x && it.y() == y)) {
            Tile tile = grid.getSpot(x, y).getTile();
            showPreview(tile);
            int index = getTileSelection().getTiles().indexOf(tile);
            if (index >= 0 && getTileSelection().select(index)) {
                userInterface.updateTileSelection(index);
            }
        }
    }

    @Override
    public void selectTile(int index) {
        if (choosing && getTileSelection().select(index)) {
            userInterface.updateTileSelection(index);
            showPreview(getTileSelection().getSelected());
        }
    }

    @Override
    public void skip() {
        if (choosing) {
            finishChoice(Optional.empty());
        }
    }

    @Override
    public void takeOverWithComputer(int playerNumber) {
        boolean waiting = choosing && current.owner().getNumber() == playerNumber;
        super.takeOverWithComputer(playerNumber);
        if (waiting) {
            finishChoice(playerAI.chooseWagonTarget(current.owner(), grid, targets)); // the human who moves the wagon is gone
        }
    }

    @Override
    public OptionalInt getActivePlayerNumber() {
        return choosing ? OptionalInt.of(current.owner().getNumber()) : super.getActivePlayerNumber();
    }

    @Override
    protected void entry() {
        advance();
    }

    @Override
    protected void exit() {
        hideChoice();
    }

    // moves the wagons of the computer players and asks the first human owner, or ends the turn if there is none left.
    private void advance() {
        while (true) {
            current = round.pollWagonJump();
            if (current == null) {
                endTurn();
                return;
            }
            targets = grid.getWagonTargets(grid.getSpot(current.x(), current.y()), settings);
            if (targets.isEmpty()) {
                continue;
            }
            if (!current.owner().isComputerControlled()) {
                askHuman();
                return;
            }
            place(current.owner(), playerAI.chooseWagonTarget(current.owner(), grid, targets));
        }
    }

    private void askHuman() {
        Player owner = current.owner();
        choosing = true;
        owner.restrictMeeplesTo(MeepleKind.WAGON); // the previews and buttons show the wagon positions only
        Set<Tile> tiles = new LinkedHashSet<>();
        targets.forEach(it -> tiles.add(grid.getSpot(it.x(), it.y()).getTile()));
        List<Tile> listed = new ArrayList<>(tiles).subList(0, Math.min(tiles.size(), GameSettings.MAXIMAL_TILES_ON_HAND));
        getTileSelection().reset(listed);
        userInterface.showTileSelection(owner, getTileSelection().getTiles(), 0);
        showPreview(getTileSelection().getSelected());
    }

    private void showPreview(Tile tile) {
        if (selected != null) {
            userInterface.resetMeeplePreview(selected.getGridSpot());
        }
        selected = tile;
        userInterface.showMeeplePreview(tile, current.owner());
        userInterface.showMeepleSelection(tile, current.owner());
    }

    private void hideChoice() {
        if (choosing) {
            current.owner().restrictMeeplesTo(null);
            userInterface.hideTileSelection();
            userInterface.hideMeepleSelection();
            if (selected != null) {
                userInterface.resetMeeplePreview(selected.getGridSpot());
            }
        }
        choosing = false;
        selected = null;
    }

    private void finishChoice(Optional<WagonTarget> choice) {
        Player owner = current.owner();
        hideChoice();
        place(owner, choice);
        advance();
    }

    // places the wagon on the chosen feature, or leaves it unplaced, and records the decision.
    private void place(Player owner, Optional<WagonTarget> choice) {
        if (choice.isEmpty()) {
            getRecorder().wagonMoved(null);
            return;
        }
        WagonTarget wanted = choice.get();
        findTarget(wanted.x(), wanted.y(), wanted.position()).orElseThrow(() -> new IllegalStateException("The wagon cannot move to " + wanted));
        Tile tile = grid.getSpot(wanted.x(), wanted.y()).getTile();
        tile.placeMeeple(owner, wanted.position(), MeepleKind.WAGON, settings);
        getRecorder().wagonMoved(wanted);
        userInterface.showMeeple(tile, wanted.position(), owner);
        updateScores();
    }

    // a target on a tile can be chosen by any position of the feature on that tile.
    private Optional<WagonTarget> findTarget(int x, int y, GridDirection position) {
        Tile tile = grid.getSpot(x, y).getTile();
        return targets.stream().filter(it -> it.x() == x && it.y() == y && (it.position() == position || tile.hasConnection(it.position(), position)))
                .findFirst();
    }

    private void endTurn() {
        if (round.isOver()) {
            changeState(StateGameOver.class);
        } else {
            round.nextTurn();
            userInterface.setActivePlayer(round.getActivePlayer());
            changeState(StatePlacing.class);
        }
    }
}
