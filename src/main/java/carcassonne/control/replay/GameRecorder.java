package carcassonne.control.replay;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

import carcassonne.control.replay.GameRecord.BuyBack;
import carcassonne.control.replay.GameRecord.Drop;
import carcassonne.control.replay.GameRecord.Gold;
import carcassonne.control.replay.GameRecord.Move;
import carcassonne.control.replay.GameRecord.TowerFloor;
import carcassonne.control.replay.GameRecord.TowerMeeple;
import carcassonne.control.replay.GameRecord.Wagon;
import carcassonne.model.MeepleKind;
import carcassonne.model.Tower;
import carcassonne.model.grid.GridDirection;
import carcassonne.model.grid.WagonTarget;
import carcassonne.model.tile.Tile;
import carcassonne.model.tile.TileRotation;
import carcassonne.settings.GameSettings;

/**
 * Records the decisions of the game that is currently played by a state machine. The states report to it, so every game
 * can be replayed, whoever played it.
 */
public class GameRecorder {
    private GameRecord start;
    private final List<GameRecord.Decision> decisions = new ArrayList<>();
    private Move pendingMove;
    private Gold pendingGold;
    private GameRecord.Decision pendingTower;
    private List<Integer> scores = List.of();
    private boolean aborted;
    private Consumer<GameRecord> finishListener;

    /**
     * Starts the record of a new round and discards the previous one.
     * @param settings are the settings of the round.
     * @param playerCount is the number of players.
     * @param seed is the seed of the tile stack.
     */
    public synchronized void startRound(GameSettings settings, int playerCount, long seed) {
        start = GameRecord.start(settings, playerCount, seed);
        decisions.clear();
        pendingMove = null;
        pendingTower = null;
        scores = List.of();
        aborted = false;
    }

    /**
     * Reports a placed tile. The move is complete when {@link #turnEnded()} is called.
     * @param tile is the placed tile with its rotation.
     * @param x is the x coordinate of the placement.
     * @param y is the y coordinate of the placement.
     */
    public synchronized void tilePlaced(Tile tile, int x, int y) {
        pendingMove = new Move(tile.getType(), TileRotation.values()[tile.getImageIndex()], x, y, null, false);
        pendingGold = null;
        pendingTower = null;
    }

    /**
     * Reports the meeple that was placed on the tile of the current move.
     * @param position is the position of the meeple on the tile.
     * @param kind is the kind of the meeple.
     * @param companion is the builder or pig next to the meeple, or null for none.
     */
    public synchronized void meeplePlaced(GridDirection position, MeepleKind kind, MeepleKind companion) {
        if (pendingMove != null) {
            pendingMove = new Move(pendingMove.tile(), pendingMove.rotation(), pendingMove.x(), pendingMove.y(), position, kind, companion);
        }
    }

    /**
     * Reports that the turn ended after a tile placement, with or without meeple.
     */
    public synchronized void turnEnded() {
        if (pendingMove != null) {
            decisions.add(pendingMove);
            pendingMove = null;
            if (pendingGold != null) {
                decisions.add(pendingGold); // the choice follows the move, as the replay asks for it after the move
            }
            if (pendingTower != null) {
                decisions.add(pendingTower);
            }
        }
        pendingGold = null;
        pendingTower = null;
    }

    /**
     * Reports a floor that the player built on a tower instead of placing a meeple. The captured meeple follows.
     * @param x is the x coordinate of the tile with the tower.
     * @param y is the y coordinate of the tile with the tower.
     */
    public synchronized void towerFloorBuilt(int x, int y) {
        pendingTower = new TowerFloor(x, y, null);
    }

    /**
     * Reports the meeple that the floor of the current move captured, or that it captured none.
     * @param capture is the captured meeple, or null.
     */
    public synchronized void towerCaptured(Tower.Capture capture) {
        if (pendingTower instanceof TowerFloor floor) {
            pendingTower = new TowerFloor(floor.x(), floor.y(), capture);
        }
    }

    /**
     * Reports a meeple that the player put on a tower instead of a feature.
     * @param x is the x coordinate of the tile with the tower.
     * @param y is the y coordinate of the tile with the tower.
     * @param kind is the kind of the meeple.
     */
    public synchronized void towerMeeplePlaced(int x, int y, MeepleKind kind) {
        pendingTower = new TowerMeeple(x, y, kind);
    }

    /**
     * Reports a captured meeple that the active player bought back. It is recorded where it happened, which can be after
     * the tile of the turn was placed, and replayed at the start of the turn.
     * @param jailer is the number of the player who held the meeple.
     * @param kind is the kind of the meeple.
     */
    public synchronized void boughtBack(int jailer, MeepleKind kind) {
        decisions.add(new BuyBack(jailer, kind));
    }

    /**
     * Reports the tile that got the second gold ingot for the tile of the current move.
     * @param target is the tile with the ingot.
     */
    public synchronized void goldPlaced(Tile target) {
        pendingGold = new Gold(target.getGridSpot().getX(), target.getGridSpot().getY());
    }

    /**
     * Reports the choice of a wagon owner after the feature of the wagon was scored.
     * @param target is the feature the wagon moved to, or null if it was left unplaced.
     */
    public synchronized void wagonMoved(WagonTarget target) {
        decisions.add(new Wagon(target));
    }

    /**
     * Reports a tile that was put back under the stack instead of placing a tile.
     * @param tile is the dropped tile.
     */
    public synchronized void tileDropped(Tile tile) {
        decisions.add(new Drop(tile.getType()));
    }

    /**
     * Reports the end of the round. A tile placement without a finished turn is not part of the record.
     * @param finalScores are the final scores of the players.
     * @param wasAborted tells whether the round was aborted before it was over.
     */
    public synchronized void finishRound(List<Integer> finalScores, boolean wasAborted) {
        pendingMove = null;
        pendingGold = null;
        pendingTower = null;
        scores = List.copyOf(finalScores);
        aborted = wasAborted;
        if (finishListener != null) {
            getRecord().ifPresent(finishListener);
        }
    }

    /**
     * Sets what happens with the record when a round ends.
     * @param listener receives the record of every round that ends, or is null for nothing.
     */
    public synchronized void setFinishListener(Consumer<GameRecord> listener) {
        finishListener = listener;
    }

    /**
     * Returns the record of the current or the last round.
     * @return the record, or empty if no round was started.
     */
    public synchronized Optional<GameRecord> getRecord() {
        if (start == null) {
            return Optional.empty();
        }
        return Optional.of(start.withDecisions(decisions).withResult(scores, aborted));
    }
}
