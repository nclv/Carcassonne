package carcassonne.model.ai;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;

import carcassonne.model.Player;
import carcassonne.model.grid.Grid;
import carcassonne.model.grid.GridDirection;
import carcassonne.model.grid.GridPattern;
import carcassonne.model.grid.GridSpot;
import carcassonne.model.terrain.TerrainType;
import carcassonne.model.tile.Tile;
import carcassonne.model.tile.TileRotation;
import carcassonne.model.tile.TileStack;

/**
 * Estimates what unfinished castles, roads and monasteries are still worth, from the tiles that are left on the stack.
 * A free spot is filled by the next tiles with a chance that depends on how many remaining tiles fit it: every one of
 * them is drawn by one of the players before the game ends, so the chance per remaining tile is one divided by the
 * number of players. A pattern is completed with the chance that all of its open spots are filled. The estimate of a
 * castle or a road is that chance times 80% of the points that completing it adds; the estimate of a monastery is the
 * expected number of missing tiles around it.
 */
public class CompletionOdds implements PatternPotential {
    private static final double COMPLETION_SHARE = 0.8; // a pattern that is likely to close is not certain to close
    private static final double CERTAIN = 0.85; // chances above this count as certain
    private static final int KEY_BASE = 8; // more than the number of terrain types plus one
    private static final int KEY_COUNT = KEY_BASE * KEY_BASE * KEY_BASE * KEY_BASE;
    private static final GridDirection[] SIDES = GridDirection.directNeighbors().toArray(new GridDirection[0]);
    private static final double MONASTERY_TILES_PER_STACK_SIZE = 3.0;

    private final List<Candidate> candidates = new ArrayList<>();
    private final double[] oddsBySurroundings = new double[KEY_COUNT];
    private final double chancePerTile;
    private final int stackSize;

    private record Candidate(Tile tile, int count, List<TileRotation> rotations) {
    }

    /**
     * Creates the estimate for the current state of the stack.
     * @param stack is the tile stack, which tells the remaining tiles.
     * @param players is the number of players.
     */
    public CompletionOdds(TileStack stack, int players) {
        stack.getRemainingTypes().forEach((type, count) -> {
            Tile tile = new Tile(type);
            candidates.add(new Candidate(tile, count, List.copyOf(tile.getPossibleRotations())));
        });
        Arrays.fill(oddsBySurroundings, Double.NaN); // not known yet
        chancePerTile = 1.0 / players;
        stackSize = stack.getSize();
    }

    @Override
    public double of(Collection<GridPattern> patterns, Player actingPlayer) {
        double sum = 0;
        for (GridPattern pattern : patterns) {
            sum += of(pattern, actingPlayer);
        }
        return sum;
    }

    /**
     * Returns the chance that a free spot is filled before the game ends, which depends on the remaining tiles that fit it
     * in any rotation.
     * @param spot is the free spot.
     * @return the chance between 0 and 1.
     */
    public double oddsToFill(GridSpot spot) {
        Grid grid = spot.getGrid();
        TerrainType[] required = new TerrainType[4];
        int key = 0;
        for (int index = 0; index < SIDES.length; index++) {
            GridDirection direction = SIDES[index];
            int x = spot.getX() + direction.getX();
            int y = spot.getY() + direction.getY();
            if (x >= 0 && y >= 0 && x < grid.getWidth() && y < grid.getHeight()) {
                Tile neighbor = grid.getSpot(x, y).getTile();
                if (neighbor != null && !neighbor.isAbbey()) { // the abbey fits to every side
                    required[index] = neighbor.getTerrain(direction.opposite());
                }
            }
            key = key * KEY_BASE + (required[index] == null ? 0 : required[index].ordinal() + 1);
        }
        if (Double.isNaN(oddsBySurroundings[key])) {
            oddsBySurroundings[key] = 1 - Math.pow(1 - chancePerTile, countFitting(required));
        }
        return oddsBySurroundings[key];
    }

    /**
     * Returns the chance that a pattern is completed before the game ends.
     * @param pattern is the pattern.
     * @return the chance between 0 and 1.
     */
    public double completionChance(GridPattern pattern) {
        if (pattern.isComplete()) {
            return 1;
        }
        if (pattern.isBlocked()) {
            return 0;
        }
        double chance = 1;
        for (GridSpot spot : pattern.getOpenSpots()) {
            chance *= oddsToFill(spot);
        }
        return chance;
    }

    private double of(GridPattern pattern, Player actingPlayer) {
        TerrainType type = pattern.getType();
        if (pattern.isComplete() || type == TerrainType.FIELDS) {
            return 0;
        }
        List<Player> owners = pattern.getDominantPlayers();
        if (owners.isEmpty()) {
            return 0;
        }
        double chance = completionChance(pattern);
        double points;
        if (type == TerrainType.MONASTERY) {
            double expectedTiles = pattern.getOpenSpots().stream().mapToDouble(this::oddsToFill).sum();
            points = Math.min(expectedTiles, stackSize / MONASTERY_TILES_PER_STACK_SIZE) / owners.size();
        } else {
            double certainty = chance > CERTAIN ? 1 : chance;
            int gain = share(pattern.getPatternScoreIfComplete(), owners.size()) - share(pattern.getPatternScore(), owners.size());
            points = COMPLETION_SHARE * certainty * gain;
        }
        double sum = 0;
        for (Player owner : owners) {
            sum += owner == actingPlayer ? points : -points;
        }
        return sum;
    }

    private static int share(int score, int owners) {
        return (int) Math.ceil(score / (double) owners);
    }

    private int countFitting(TerrainType[] required) {
        int count = 0;
        for (Candidate candidate : candidates) {
            for (TileRotation rotation : candidate.rotations()) {
                candidate.tile().rotateTo(rotation);
                if (fits(candidate.tile(), required)) {
                    count += candidate.count();
                    break;
                }
            }
        }
        return count;
    }

    private static boolean fits(Tile tile, TerrainType[] required) {
        int index = 0;
        for (GridDirection direction : GridDirection.directNeighbors()) {
            if (required[index] != null && tile.getTerrain(direction) != required[index]) {
                return false;
            }
            index++;
        }
        return true;
    }
}
