package carcassonne.benchmark;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import carcassonne.model.Player;
import carcassonne.model.ai.AbstractCarcassonneMove;
import carcassonne.model.ai.ArtificialIntelligence;
import carcassonne.model.grid.Grid;
import carcassonne.model.grid.WagonTarget;
import carcassonne.model.tile.Tile;
import carcassonne.model.tile.TileStack;

/**
 * The state machine knows a single {@link ArtificialIntelligence} for all computer players. This adapter forwards every
 * call to the AI of the seat that is currently moving, so different strategies can play against each other, and it
 * measures how long each seat spends thinking.
 */
class SeatDispatchingAI implements ArtificialIntelligence {
    private final List<ArtificialIntelligence> seats;
    private final long[] thinkNanos;
    private final int[] moves;
    private ArtificialIntelligence active;

    SeatDispatchingAI(List<ArtificialIntelligence> seats) {
        this.seats = new ArrayList<>(seats);
        thinkNanos = new long[seats.size()];
        moves = new int[seats.size()];
        active = seats.getFirst();
    }

    @Override
    public Optional<AbstractCarcassonneMove> getCurrentMove() {
        return active.getCurrentMove();
    }

    @Override
    public Optional<AbstractCarcassonneMove> calculateBestMoveFor(Collection<Tile> tiles, Player player, Grid grid, TileStack stack) {
        int seat = player.getNumber();
        active = seats.get(seat);
        long start = System.nanoTime();
        Optional<AbstractCarcassonneMove> move = active.calculateBestMoveFor(tiles, player, grid, stack);
        thinkNanos[seat] += System.nanoTime() - start;
        moves[seat]++;
        return move;
    }

    @Override
    public Tile chooseTileToDrop(Collection<Tile> tiles) {
        return active.chooseTileToDrop(tiles);
    }

    @Override
    public Optional<WagonTarget> chooseWagonTarget(Player player, Grid grid, List<WagonTarget> targets) {
        return seats.get(player.getNumber()).chooseWagonTarget(player, grid, targets);
    }

    long thinkNanos(int seat) {
        return thinkNanos[seat];
    }

    int moves(int seat) {
        return moves[seat];
    }
}
