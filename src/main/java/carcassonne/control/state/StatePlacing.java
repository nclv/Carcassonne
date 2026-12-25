package carcassonne.control.state;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

import carcassonne.control.GameUserInterface;
import carcassonne.control.MessageType;
import carcassonne.model.Meeple;
import carcassonne.model.MeepleKind;
import carcassonne.model.Player;
import carcassonne.model.ai.AbstractCarcassonneMove;
import carcassonne.model.ai.ArtificialIntelligence;
import carcassonne.model.grid.GridDirection;
import carcassonne.model.grid.GridSpot;
import carcassonne.model.terrain.RotationDirection;
import carcassonne.model.terrain.TerrainType;
import carcassonne.model.tile.Tile;
import carcassonne.settings.GameSettings;
import carcassonne.settings.RuleOption;
import carcassonne.util.Messages;

/**
 * The specific state when a Tile can be placed.
 * @author Timur Saglam
 */
public class StatePlacing extends AbstractGameState {

    /**
     * Constructor of the state.
     * @param stateMachine is the state machine managing this state.
     * @param settings are the game settings.
     * @param userInterface is the user interface that presents the game.
     * @param playerAI is the current AI strategy.
     */
    public StatePlacing(StateMachine stateMachine, GameSettings settings, GameUserInterface userInterface, ArtificialIntelligence playerAI) {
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
        throw new IllegalStateException("Placing meeples in StatePlacing is not allowed.");
    }

    @Override
    public void placeTile(int x, int y) {
        if (!round.getActivePlayer().isComputerControlled()) {
            Tile tile = getTileSelection().getSelected();
            placeTile(tile, x, y, false);
        }
    }

    @Override
    public void takeOverWithComputer(int playerNumber) {
        boolean waiting = isTurnOf(playerNumber) && !round.getActivePlayer().isComputerControlled();
        super.takeOverWithComputer(playerNumber);
        if (waiting) {
            placeTileWithAI(round.getActivePlayer()); // the human who was asked for a tile is gone
        }
    }

    @Override
    public void selectTile(int index) {
        if (!round.getActivePlayer().isComputerControlled() && getTileSelection().select(index)) {
            userInterface.updateTileSelection(getTileSelection().getSelectedIndex());
        }
    }

    @Override
    public void rotateTile(RotationDirection direction) {
        if (!round.getActivePlayer().isComputerControlled() && getTileSelection().rotate(direction)) {
            userInterface.updateTileSelection(getTileSelection().getSelectedIndex());
        }
    }

    @Override
    public void skip() {
        if (round.getActivePlayer().isComputerControlled() || getTileSelection().getSelected().isAbbey()) {
            return;
        }
        if (discardsUnplaceableTiles() && grid.canPlace(getTileSelection().getSelected())) {
            userInterface.showMessage(MessageType.WARNING, Messages.get("game.mustPlace"));
            return;
        }
        skipPlacingTile();
    }

    // As in the board game a tile that fits nowhere is discarded and the player draws another one. With more tiles on the
    // hand or
    // in old replays a skipped tile goes under the stack and the turn passes.
    private boolean discardsUnplaceableTiles() {
        return settings.getTilesPerPlayer() == 1 && !settings.isEnabled(RuleOption.LEGACY_TILE_DROPPING);
    }

    private void skipPlacingTile() {
        Optional<Tile> dropped = getTileToDrop();
        boolean discard = discardsUnplaceableTiles() && dropped.isPresent();
        dropped.ifPresent(it -> {
            if (!discard) {
                tileStack.putBack(it);
            }
            if (!round.getActivePlayer().dropTile(it)) {
                throw new IllegalStateException("Cannot drop tile " + it + "from player " + round.getActivePlayer());
            }
            getRecorder().tileDropped(it);
        });
        if (!discard) {
            round.nextTurn();
            userInterface.setActivePlayer(round.getActivePlayer());
        }
        changeState(StatePlacing.class);
    }

    private void placeTile(Tile tile, int x, int y, boolean highlightPlacement) {
        if (grid.place(x, y, tile)) {
            round.getActivePlayer().dropTile(tile);
            getRecorder().tilePlaced(tile, x, y);
            userInterface.showTile(tile, x, y);
            setBuilderAside(grid.getSpot(x, y));
            if (highlightPlacement) {
                userInterface.highlightPlacement(x, y);
            }
            GridSpot spot = grid.getSpot(x, y);
            highlightSurroundings(spot);
            changeState(settings.isGoldMinesEnabled() && tile.isGoldMine() ? StateGold.class : StateManning.class);
        }
    }

    // A tile that continues a road or castle with the builder of the active player on it sends the builder next to the
    // stacks,
    // which gives the player a second turn at the end of this one.
    private void setBuilderAside(GridSpot spot) {
        Player player = round.getActivePlayer();
        for (GridDirection position : GridDirection.values()) {
            TerrainType terrain = spot.getTile().getTerrain(position);
            if (terrain != TerrainType.ROAD && terrain != TerrainType.CASTLE) {
                continue;
            }
            for (Meeple host : spot.createPattern(position).getMeepleList()) {
                if (host.getOwner() == player && host.getCompanion() != null && host.getCompanion().getKind() == MeepleKind.BUILDER) {
                    player.setBuilderAside(host.detachCompanion());
                    userInterface.showMeeple(host.getLocation().getTile(), host.getPosition(), player);
                    return;
                }
            }
        }
    }

    private void placeTileWithAI(Player player) {
        long startTime = System.nanoTime();
        Optional<AbstractCarcassonneMove> bestMove = playerAI.calculateBestMoveFor(tilesToPlace(player), player, grid, tileStack);
        waitForUI();
        waitForRemainingMoveDelay(startTime);
        userInterface.resetPlacementHighlights(player);
        bestMove.ifPresentOrElse(it -> {
            Tile tile = it.getOriginalTile();
            tile.rotateTo(it.getRequiredTileRotation());
            placeTile(tile, it.getX(), it.getY(), round.hasHumanPlayers());
        }, this::skipPlacingTile);
    }

    private Collection<Tile> tilesToPlace(Player player) {
        List<Tile> tiles = new ArrayList<>(player.getHandOfTiles());
        if (player.hasAbbey() && grid.hasHole()) {
            tiles.add(player.getAbbey()); // the player can place the abbey instead of a land tile
        }
        return tiles;
    }

    private void waitForRemainingMoveDelay(long startTime) {
        long remainingDelay = settings.getAIMoveDelay() - TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startTime);
        if (remainingDelay > 0) {
            try {
                Thread.sleep(remainingDelay);
            } catch (InterruptedException _) {
                Thread.currentThread().interrupt();
            }
        }
    }

    private Optional<Tile> getTileToDrop() {
        if (round.getActivePlayer().isComputerControlled()) {
            Collection<Tile> handOfTiles = round.getActivePlayer().getHandOfTiles();
            if (handOfTiles.isEmpty()) {
                return Optional.empty();
            }
            return Optional.of(playerAI.chooseTileToDrop(handOfTiles));
        }
        return Optional.of(getTileSelection().getSelected());
    }

    private void waitForUI() {
        try {
            userInterface.awaitPresentation();
        } catch (InterruptedException exception) {
            exception.printStackTrace();
            Thread.currentThread().interrupt();
            userInterface.showMessage(MessageType.ERROR, Messages.get("game.interrupted") + System.lineSeparator() + exception.getMessage());
        }
    }

    @Override
    protected void entry() {
        Player player = round.getActivePlayer();
        if (player.isComputerControlled()) {
            buyBackWithAI(player);
        }
        if (player.hasSpaceInHand() && !tileStack.isEmpty()) {
            player.addTile(tileStack.drawTile());
        }
        updateStackSize();
        List<Tile> tiles = new ArrayList<>(tilesToPlace(player));
        if (round.isOver() || round.isOutOfTiles(player)) {
            changeState(StateGameOver.class);
        } else if (tiles.isEmpty()) {
            round.nextTurn(); // players without tiles are skipped
            userInterface.setActivePlayer(round.getActivePlayer());
            changeState(StatePlacing.class);
        } else if (player.isComputerControlled()) {
            placeTileWithAI(player);
        } else {
            getTileSelection().reset(tiles);
            userInterface.showTileSelection(player, getTileSelection().getTiles(), getTileSelection().getSelectedIndex());
        }
    }

    @Override
    protected boolean buyBackAllowed() {
        return settings.isTowerEnabled() && !round.getActivePlayer().isComputerControlled();
    }

    @Override
    protected void exit() {
        userInterface.hideTileSelection();
    }

}
