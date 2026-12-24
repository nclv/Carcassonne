package carcassonne.model.tile;

import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Random;
import java.util.Set;

import carcassonne.model.terrain.TerrainType;

/**
 * The stack of tiles for a game.
 * @author Timur Saglam
 */
public class TileStack {
    private final List<Tile> tiles;
    private final Queue<Tile> returnedTiles;
    private final Set<Tile> returnHistory;
    private final int multiplier;
    private final int initialSize;

    /**
     * Basic constructor, creates the tile stack.
     * @param distribution is the tile distribution according which the stack is filled.
     * @param multiplicator is the tile stack multiplier, meaning how often the distribution is added to the stack.
     */
    public TileStack(TileDistribution distribution, int multiplicator) {
        this(distribution, multiplicator, null);
    }

    /**
     * Creates a tile stack with a pseudo-random tile order and pseudo-random tile rotations.
     * @param distribution is the tile distribution according which the stack is filled.
     * @param multiplier is the tile stack multiplier, meaning how often the distribution is added to the stack.
     * @param sortingSeed is the seed for the tile order and rotations. The same seed creates the same stack. If it is null,
     * the stack is random.
     */
    public TileStack(TileDistribution distribution, int multiplier, Long sortingSeed) {
        this.multiplier = multiplier;
        tiles = new LinkedList<>();  // LinkedList is better for a stack here
        returnedTiles = new LinkedList<>();
        returnHistory = new HashSet<>();
        fillStack(distribution);
        initialSize = getSize();
        Random random = sortingSeed == null ? new Random() : new Random(sortingSeed);
        rotateRandomly(random);
        Collections.shuffle(tiles, random);
        tiles.sort(Comparator.comparingInt(TileStack::phase)); // the river comes first and ends with its lake, stable after the shuffle
    }

    private static int phase(Tile tile) {
        if (!tile.getType().containsTerrain(TerrainType.RIVER)) {
            return 2;
        }
        return tile.getType() == TileType.RiverLake ? 1 : 0;
    }

    /**
     * Draws random tile from the stack and returns it.
     * @return the tile or null if the stack is empty.
     */
    public Tile drawTile() {
        if (tiles.isEmpty() && returnedTiles.isEmpty()) {
            return null; // no tile to draw!
        }
        if (tiles.isEmpty()) {
            return returnedTiles.poll();
        }

        return tiles.removeFirst();
    }

    /**
     * Returns the initial size of the stack.
     * @return the size of the full stack.
     */
    public int getInitialSize() {
        return initialSize;
    }

    /**
     * Counts the tiles that are left on the stack per tile type, without their order. Players can count the tiles, too.
     * @return the number of remaining tiles for every type that is left.
     */
    public Map<TileType, Integer> getRemainingTypes() {
        Map<TileType, Integer> counts = new EnumMap<>(TileType.class);
        for (Tile tile : tiles) {
            counts.merge(tile.getType(), 1, Integer::sum);
        }
        for (Tile tile : returnedTiles) {
            counts.merge(tile.getType(), 1, Integer::sum);
        }
        return counts;
    }

    /**
     * Getter for the size of the stack.
     * @return the amount of tiles on the stack.
     */
    public int getSize() {
        return tiles.size() + returnedTiles.size();
    }

    /**
     * Checks whether the tile stack is empty.
     * @return true if empty.
     */
    public boolean isEmpty() {
        return tiles.isEmpty() && returnedTiles.isEmpty();
    }

    /**
     * Returns a tile that is not placed under the stack.
     * @param tile is the tile to put back under the stack.
     */
    public void putBack(Tile tile) {
        if (tile.isPlaced()) {
            throw new IllegalArgumentException("Cannot return a placed tile!");
        }
        if (returnHistory.add(tile)) { // tiles can only be returned once!
            returnedTiles.add(tile);
        }
    }

    private void fillStack(TileDistribution distribution) {
        for (TileType tileType : TileType.validTiles()) {
            if (tileType == TileType.RiverSpring || tileType == TileType.Abbey) {
                continue; // the spring is the first tile of the grid, every player has an abbey
            }
            int amount = distribution.getQuantity(tileType) * multiplier;
            for (int i = 0; i < amount; i++) {
                tiles.add(new Tile(tileType));
            }
        }
    }

    private void rotateRandomly(Random random) {
        for (Tile tile : tiles) {
            // Random orientation with equal chance for each orientation.
            int rotations = random.nextInt(TileRotation.values().length);
            tile.rotateTo(TileRotation.values()[rotations]);
        }
    }
}
