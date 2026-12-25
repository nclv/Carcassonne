package carcassonne.control.state;

import java.util.List;

import carcassonne.control.GameUserInterface;
import carcassonne.control.MessageType;
import carcassonne.model.Player;
import carcassonne.model.ai.ArtificialIntelligence;
import carcassonne.model.grid.GridDirection;
import carcassonne.model.grid.GridSpot;
import carcassonne.model.tile.Tile;
import carcassonne.settings.GameSettings;
import carcassonne.util.Messages;

/**
 * The state after a tile with a gold symbol was placed. The first gold ingot lies on the placed tile. The second one
 * goes on a tile of the player's choice that is directly or diagonally next to the placed tile. A human player chooses
 * it by clicking the tile on the grid or in the list of the tile selection, a computer player lets the AI choose. No
 * ingot is placed once the supply is empty. Then the player places the meeple as usual.
 */
public class StateGold extends AbstractGameState {
    private List<Tile> candidates = List.of();
    private List<Tile> previousTiles = List.of();
    private int previousIndex;
    private boolean choosing;
    private boolean explained;

    /**
     * Constructor of the state.
     * @param stateMachine is the state machine managing this state.
     * @param settings are the game settings.
     * @param userInterface is the user interface that presents the game.
     * @param playerAI is the current AI strategy.
     */
    public StateGold(StateMachine stateMachine, GameSettings settings, GameUserInterface userInterface, ArtificialIntelligence playerAI) {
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
        // the meeple comes after the ingots
    }

    @Override
    public void placeTile(int x, int y) {
        if (choosing) {
            candidates.stream().filter(it -> it.getGridSpot().getX() == x && it.getGridSpot().getY() == y).findFirst().ifPresent(this::finishChoice);
        }
    }

    @Override
    public void selectTile(int index) {
        if (choosing && index >= 0 && index < getTileSelection().getTiles().size()) {
            finishChoice(getTileSelection().getTiles().get(index));
        }
    }

    @Override
    public void skip() {
        if (choosing) {
            userInterface.showMessage(MessageType.WARNING, Messages.get("game.goldTarget"));
        }
    }

    @Override
    public void takeOverWithComputer(int playerNumber) {
        boolean waiting = choosing && isTurnOf(playerNumber);
        super.takeOverWithComputer(playerNumber);
        if (waiting) {
            finishChoice(playerAI.chooseGoldTile(round.getActivePlayer(), grid, candidates)); // the human who places the ingot is gone
        }
    }

    @Override
    protected void entry() {
        Player player = round.getActivePlayer();
        Tile placed = getSelectedTile();
        putIngot(placed);
        candidates = grid.getNeighbors(placed.getGridSpot(), false, GridDirection.neighbors()).stream().map(GridSpot::getTile).toList();
        if (round.goldLeft() <= 0 || candidates.isEmpty()) {
            changeState(StateManning.class);
        } else if (player.isComputerControlled()) {
            finishChoice(playerAI.chooseGoldTile(player, grid, candidates));
        } else {
            askHuman(player);
        }
    }

    @Override
    protected void exit() {
        hideChoice();
    }

    private void askHuman(Player player) {
        if (!explained) {
            explained = true;
            userInterface.showMessage(MessageType.INFO, Messages.get("game.goldTarget"));
        }
        previousTiles = getTileSelection().getTiles();
        previousIndex = getTileSelection().getSelectedIndex();
        choosing = true;
        getTileSelection().reset(candidates.subList(0, Math.min(candidates.size(), GameSettings.MAXIMAL_TILES_ON_HAND)));
        userInterface.showTileSelection(player, getTileSelection().getTiles(), 0);
    }

    private void hideChoice() {
        if (choosing) {
            choosing = false;
            userInterface.hideTileSelection();
            getTileSelection().reset(previousTiles);
            getTileSelection().select(previousIndex);
        }
    }

    private void finishChoice(Tile target) {
        if (!candidates.contains(target)) {
            throw new IllegalStateException("A gold ingot cannot go on " + target);
        }
        hideChoice();
        putIngot(target);
        getRecorder().goldPlaced(target);
        changeState(StateManning.class);
    }

    // places an ingot from the supply on a tile and shows it.
    private void putIngot(Tile tile) {
        if (round.placeGold(tile)) {
            userInterface.showGold(tile, tile.getGoldIngots());
        }
    }
}
