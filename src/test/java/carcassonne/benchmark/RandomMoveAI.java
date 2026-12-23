package carcassonne.benchmark;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;

import carcassonne.model.Player;
import carcassonne.model.ai.AbstractCarcassonneMove;
import carcassonne.model.ai.ArtificialIntelligence;
import carcassonne.model.grid.Grid;
import carcassonne.model.tile.Tile;
import carcassonne.model.tile.TileRotation;
import carcassonne.model.tile.TileStack;
import carcassonne.settings.GameSettings;

/**
 * Weakest baseline: picks a legal tile placement uniformly at random and then one of the meeple options (including no
 * meeple) of that placement uniformly at random.
 */
class RandomMoveAI implements ArtificialIntelligence {
    private final GameSettings settings;
    private final Random random;
    private Optional<AbstractCarcassonneMove> currentMove = Optional.empty();

    RandomMoveAI(GameSettings settings, Random random) {
        this.settings = settings;
        this.random = random;
    }

    @Override
    public Optional<AbstractCarcassonneMove> getCurrentMove() {
        return currentMove;
    }

    @Override
    public Optional<AbstractCarcassonneMove> calculateBestMoveFor(Collection<Tile> tiles, Player player, Grid grid, TileStack stack) {
        Map<Placement, List<AbstractCarcassonneMove>> movesByPlacement = new LinkedHashMap<>();
        for (Tile tile : tiles) {
            for (AbstractCarcassonneMove move : grid.getPossibleMoves(tile, player, settings)) {
                Placement placement = new Placement(move.getOriginalTile(), move.getX(), move.getY(), move.getRequiredTileRotation());
                movesByPlacement.computeIfAbsent(placement, _ -> new ArrayList<>()).add(move);
            }
        }
        if (movesByPlacement.isEmpty()) {
            currentMove = Optional.empty();
        } else {
            List<List<AbstractCarcassonneMove>> placements = new ArrayList<>(movesByPlacement.values());
            List<AbstractCarcassonneMove> options = placements.get(random.nextInt(placements.size()));
            currentMove = Optional.of(options.get(random.nextInt(options.size())));
        }
        return currentMove;
    }

    @Override
    public Tile chooseTileToDrop(Collection<Tile> tiles) {
        return tiles.stream().skip(random.nextInt(tiles.size())).findFirst().orElseThrow();
    }

    private record Placement(Tile tile, int x, int y, TileRotation rotation) {
    }
}
