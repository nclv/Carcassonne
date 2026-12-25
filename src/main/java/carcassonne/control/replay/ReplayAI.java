package carcassonne.control.replay;

import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import carcassonne.control.replay.GameRecord.BuyBack;
import carcassonne.control.replay.GameRecord.Decision;
import carcassonne.control.replay.GameRecord.Drop;
import carcassonne.control.replay.GameRecord.Gold;
import carcassonne.control.replay.GameRecord.Move;
import carcassonne.control.replay.GameRecord.TowerFloor;
import carcassonne.control.replay.GameRecord.TowerMeeple;
import carcassonne.control.replay.GameRecord.Wagon;
import carcassonne.model.Player;
import carcassonne.model.Round;
import carcassonne.model.Tower;
import carcassonne.model.ai.AbstractCarcassonneMove;
import carcassonne.model.ai.ArtificialIntelligence;
import carcassonne.model.grid.Grid;
import carcassonne.model.grid.WagonTarget;
import carcassonne.model.tile.Tile;
import carcassonne.model.tile.TileRotation;
import carcassonne.model.tile.TileStack;
import carcassonne.settings.GameSettings;

/**
 * An AI that does not think but plays the decisions of a {@link GameRecord}. Every recorded move is looked up among the
 * legal moves of the current position, so a record that does not fit the rules fails instead of being played.
 */
public class ReplayAI implements ArtificialIntelligence {
    private final GameSettings settings;
    private final List<Decision> decisions;
    private int next;
    private Optional<Tower.Capture> recordedCapture = Optional.empty();
    private Optional<AbstractCarcassonneMove> currentMove = Optional.empty();

    /**
     * Thrown when the next decision is needed but all recorded decisions were played.
     */
    public static class ReplayFinishedException extends RuntimeException {
        private static final long serialVersionUID = 1L;

        /**
         * Creates the exception.
         */
        public ReplayFinishedException() {
            super("All recorded decisions were played.");
        }
    }

    /**
     * Creates the AI.
     * @param settings are the settings of the replayed game.
     * @param record is the record to play.
     */
    public ReplayAI(GameSettings settings, GameRecord record) {
        this.settings = settings;
        decisions = record.decisions();
    }

    @Override
    public Optional<AbstractCarcassonneMove> getCurrentMove() {
        return currentMove;
    }

    @Override
    public Optional<AbstractCarcassonneMove> calculateBestMoveFor(Collection<Tile> tiles, Player player, Grid grid, TileStack stack) {
        Decision decision = peek();
        if (decision instanceof Move move) {
            currentMove = Optional.of(find(move, tiles, player, grid));
            next++;
        } else {
            currentMove = Optional.empty(); // the recorded turn skipped the placement, chooseTileToDrop follows
        }
        return currentMove;
    }

    @Override
    public Tile chooseTileToDrop(Collection<Tile> tiles) {
        if (peek() instanceof Drop drop) {
            next++;
            return tiles.stream().filter(it -> it.getType() == drop.tile()).findFirst()
                    .orElseThrow(() -> new IllegalStateException("Recorded drop of " + drop.tile() + " but the hand has " + tiles));
        }
        throw new IllegalStateException("A tile is dropped but the record has " + peek().toLine());
    }

    @Override
    public Optional<WagonTarget> chooseWagonTarget(Player player, Grid grid, List<WagonTarget> targets) {
        if (peek() instanceof Wagon wagon) {
            next++;
            return Optional.ofNullable(wagon.target());
        }
        throw new IllegalStateException("A wagon moves but the record has " + peek().toLine());
    }

    @Override
    public Tile chooseGoldTile(Player player, Grid grid, List<Tile> candidates) {
        if (peek() instanceof Gold gold) {
            next++;
            return candidates.stream().filter(it -> it.getGridSpot().getX() == gold.x() && it.getGridSpot().getY() == gold.y()).findFirst()
                    .orElseThrow(() -> new IllegalStateException("The recorded gold ingot cannot go on " + gold.toLine()));
        }
        throw new IllegalStateException("A gold ingot is placed but the record has " + peek().toLine());
    }

    private Decision peek() {
        if (next >= decisions.size()) {
            throw new ReplayFinishedException();
        }
        return decisions.get(next);
    }

    // the tower actions are optional, so a record can end without one, and the last turn of a game must not run out of
    // decisions
    private Decision peekOrNull() {
        return next < decisions.size() ? decisions.get(next) : null;
    }

    @Override
    public Optional<Tower.Action> chooseTowerAction(Player player, Grid grid) {
        recordedCapture = Optional.empty();
        if (peekOrNull() instanceof TowerFloor floor) {
            next++;
            recordedCapture = Optional.ofNullable(floor.capture());
            return Optional.of(new Tower.Action(floor.x(), floor.y(), false));
        }
        if (peekOrNull() instanceof TowerMeeple meeple) {
            next++;
            return Optional.of(new Tower.Action(meeple.x(), meeple.y(), true));
        }
        return Optional.empty();
    }

    @Override
    public Optional<Tower.Capture> chooseCapture(Player player, Grid grid, List<Tower.Capture> options) {
        return recordedCapture;
    }

    @Override
    public Optional<Tower.Ransom> chooseBuyBack(Player player, Round round) {
        if (peekOrNull() instanceof BuyBack buyBack) {
            next++;
            return Optional.of(new Tower.Ransom(round.getPlayer(buyBack.jailer()), buyBack.kind()));
        }
        return Optional.empty();
    }

    private AbstractCarcassonneMove find(Move move, Collection<Tile> tiles, Player player, Grid grid) {
        for (Tile tile : tiles) {
            if (tile.getType() != move.tile()) {
                continue;
            }
            for (AbstractCarcassonneMove candidate : grid.getPossibleMoves(tile, player, settings)) {
                if (candidate.getX() == move.x() && candidate.getY() == move.y() && sameRotation(candidate, tile, move.rotation())
                        && Objects.equals(candidate.getMeeplePosition(), move.meeple())) {
                    candidate.setMeepleKind(move.kind());
                    candidate.setCompanion(move.companion());
                    return candidate;
                }
            }
        }
        throw new IllegalStateException("The recorded move is not legal here: " + move.toLine());
    }

    private static boolean sameRotation(AbstractCarcassonneMove candidate, Tile tile, TileRotation rotation) {
        return candidate.getRequiredTileRotation().ordinal() % rotationCount(tile) == rotation.ordinal() % rotationCount(tile);
    }

    private static int rotationCount(Tile tile) {
        return tile.getPossibleRotations().size();
    }
}
