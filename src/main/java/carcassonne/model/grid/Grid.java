package carcassonne.model.grid;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;

import carcassonne.model.MeepleKind;
import carcassonne.model.Player;
import carcassonne.model.ai.PatternPotential;
import carcassonne.model.ai.TemporaryTile;
import carcassonne.model.ai.ZeroSumMove;
import carcassonne.model.terrain.TerrainType;
import carcassonne.model.tile.Tile;
import carcassonne.model.tile.TileRotation;
import carcassonne.model.tile.TileType;
import carcassonne.settings.GameSettings;

/**
 * The playing grid class.
 * @author Timur Saglam
 */
public class Grid {
    private final int width;
    private final int height;
    private final GridSpot[][] spots;
    private GridSpot foundation;
    private final boolean allowEnclaves;
    private boolean legacyInnsAndCathedrals;

    /**
     * Basic constructor, the first tile is the default one.
     * @param width is the grid width.
     * @param height is the grid height.
     * @param allowEnclaves determines if it is legal to enclose free spots.
     */
    public Grid(int width, int height, boolean allowEnclaves) {
        this(width, height, allowEnclaves, TileType.CastleWallRoad);
    }

    /**
     * Constructor with a specific first tile.
     * @param width is the grid width.
     * @param height is the grid height.
     * @param allowEnclaves determines if it is legal to enclose free spots.
     * @param foundationType is the type of the first tile in the middle of the grid.
     */
    public Grid(int width, int height, boolean allowEnclaves, TileType foundationType) {
        this.width = width;
        this.height = height;
        this.allowEnclaves = allowEnclaves;
        spots = new GridSpot[width][height];
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                spots[x][y] = new GridSpot(this, x, y);
            }
        }
        placeFoundation(foundationType);
    }

    /**
     * Sets whether an unfinished road with an inn or castle with a cathedral scores nothing, as in the first and second
     * edition of Inns and Cathedrals.
     * @param legacy is true for the old rule.
     */
    public void setLegacyInnsAndCathedrals(boolean legacy) {
        legacyInnsAndCathedrals = legacy;
    }

    /**
     * Returns whether an unfinished road with an inn or castle with a cathedral scores nothing.
     * @return true for the old rule of the first and second edition.
     */
    boolean isLegacyInnsAndCathedrals() {
        return legacyInnsAndCathedrals;
    }

    /**
     * Checks whether a river tile can continue the river on a spot: a river end of the tile has to meet a river, and the
     * river must not turn back against the direction it started in, which would be a U-turn.
     * @param spot is the free spot.
     * @param tile is the river tile.
     * @return true if the tile can continue the river.
     */
    boolean isRiverPlaceable(GridSpot spot, Tile tile) {
        GridDirection forbiddenExit = foundation.getTile().getType() == TileType.RiverSpring ? forbiddenRiverExit() : null;
        boolean connected = false;
        for (GridDirection direction : GridDirection.directNeighbors()) {
            if (tile.getTerrain(direction) != TerrainType.RIVER) {
                continue;
            }
            if (getNeighbor(spot, direction) != null) {
                connected = true; // the terrain of the neighbor is the same, so it is a river
            } else if (direction == forbiddenExit) {
                return false; // the river would flow back towards its spring
            }
        }
        return connected;
    }

    // the side that points against the direction the river starts in, which is the side opposite to the spring's river end
    private GridDirection forbiddenRiverExit() {
        for (GridDirection direction : GridDirection.directNeighbors()) {
            if (foundation.getTile().getTerrain(direction) == TerrainType.RIVER) {
                return direction.opposite();
            }
        }
        return null;
    }

    /**
     * Returns list of all patterns on the grid.
     * @return the list of patterns.
     */
    public List<GridPattern> getAllPatterns() {
        List<GridPattern> patterns = new LinkedList<>();
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                if (spots[x][y].isOccupied()) {
                    patterns.addAll(spots[x][y].createPatternList());
                }
            }
        }
        patterns.forEach(GridPattern::removeTileTags);  // IMPORTANT
        return patterns;
    }

    /**
     * Returns the spot of the first tile of round, the foundation tile.
     * @return the grid spot.
     */
    public GridSpot getFoundation() {
        return foundation;
    }

    /**
     * Getter for the grid height.
     * @return the height
     */
    public int getHeight() {
        return height;
    }

    /**
     * Method checks for potentially modified patterns on the grid.
     * @param spot is the spot of the last placed tile.
     * @return the list of the modified patterns.
     */
    public Collection<GridPattern> getModifiedPatterns(GridSpot spot) {
        checkParameters(spot);
        if (spot.isFree()) {
            throw new IllegalArgumentException("Can't check for patterns on an free grid space");
        }
        Collection<GridPattern> modifiedPatterns = spot.createPatternList();
        modifiedPatterns.forEach(GridPattern::removeTileTags); // VERY IMPORTANT!
        return modifiedPatterns; // get patterns.
    }

    /**
     * Returns the neighbor of a specific {@link GridSpot} in a specific direction or null of there is none.
     * @param spot is the {@link GridSpot} from which the neighbor is requested.
     * @param direction is the {@link GridDirection} where the neighbor is.
     * @return the neighboring {@link GridSpot} or null if there is no tile placed.
     */
    public GridSpot getNeighbor(GridSpot spot, GridDirection direction) {
        List<GridSpot> neighbors = getNeighbors(spot, direction);
        if (neighbors.isEmpty()) {
            return null; // return null if tile not placed or not on grid.
        }
        return neighbors.getFirst();
    }

    /**
     * Returns a list of neighbors of a specific {@link GridSpot} in specific directions.
     * @param spot is the specific {@link GridSpot}.
     * @param allowEmptySpots determines whether empty spots are included or not.
     * @param directions determines the directions where we check for neighbors. If no directions are given, the default
     * {@link GridDirection#neighbors()} is used.
     * @return the list of any neighboring {@link GridSpot}.
     */
    public List<GridSpot> getNeighbors(GridSpot spot, boolean allowEmptySpots, List<GridDirection> directions) {
        checkParameters(spot);
        ArrayList<GridSpot> neighbors = new ArrayList<>();
        for (GridDirection direction : directions) {
            int newX = direction.getX() + spot.getX();
            int newY = direction.getY() + spot.getY();
            if (isOnGrid(newX, newY) && (allowEmptySpots || spots[newX][newY].isOccupied())) {
                neighbors.add(spots[newX][newY]); // return calculated neighbor if valid:
            }
        }
        return neighbors;
    }

    /**
     * Returns a collection all possible and legal moves.
     * @param tile is the tile that is placed during the move.
     * @param player is the player that conducts the move.
     * @param settings are the game settings.
     * @return the collection of all moves.
     */
    public Collection<ZeroSumMove> getPossibleMoves(Tile tile, Player player, GameSettings settings) {
        return getPossibleMoves(tile, player, settings, PatternPotential.NONE);
    }

    /**
     * Returns a collection all possible and legal moves, each with the change of the expected future points of the patterns
     * it touches.
     * @param tile is the tile that is placed during the move.
     * @param player is the player that conducts the move.
     * @param settings are the game settings.
     * @param potential estimates the future points of patterns.
     * @return the collection of all moves.
     */
    public Collection<ZeroSumMove> getPossibleMoves(Tile tile, Player player, GameSettings settings, PatternPotential potential) {
        checkParameters(tile);
        List<GridSpot> candidateSpots = new ArrayList<>(); // free spots next to a tile, found once for all rotations!
        for (int x = 0; x < width; x++) {
            for (int y = 0; y < height; y++) {
                if (spots[x][y].isFree() && !getNeighbors(spots[x][y], false, GridDirection.directNeighbors()).isEmpty()) {
                    candidateSpots.add(spots[x][y]);
                }
            }
        }
        Map<GridSpot, Collection<GridPattern>> freeSpotPatternsBySpot = new HashMap<>(); // the same for every rotation and meeple!
        Map<GridSpot, Double> potentialBySpot = new HashMap<>(); // so is the estimate for them
        List<ZeroSumMove> possibleMoves = new ArrayList<>();
        for (TileRotation rotation : tile.getPossibleRotations()) {
            tile.rotateTo(rotation);
            for (GridSpot spot : candidateSpots) {
                possibleMoves.addAll(movesForGridSpot(player, spot, tile, settings, freeSpotPatternsBySpot, potential, potentialBySpot));
            }
        }
        possibleMoves.sort(Comparator.naturalOrder());
        return possibleMoves.reversed();
    }

    /**
     * Safe getter for tiles.
     * @param x is the x coordinate
     * @param y is the y coordinate
     * @return the spot
     * @throws IllegalArgumentException if the requested tile is out of grid.
     */
    public GridSpot getSpot(int x, int y) {
        checkParameters(x, y);
        return spots[x][y];
    }

    /**
     * Getter for the grid width.
     * @return the width
     */
    public int getWidth() {
        return width;
    }

    /**
     * Checks whether a spot on the grid would close free spots off in a direction if a tile would be placed there.
     * @param spot is the spot.
     * @param direction is the direction.
     * @return true if it does.
     */
    public boolean isClosingFreeSpotsOff(GridSpot spot, GridDirection direction) {
        boolean[][] visitedPositions = new boolean[width][height];
        visitedPositions[spot.getX()][spot.getY()] = true; // mark starting point as visited
        return !findBoundary(spot, direction, visitedPositions); // start recursion
    }

    /**
     * Checks whether a corner of a placed tile is a junction of four tiles that all have fields in their corner there. The
     * barn can only stand on such a corner.
     * @param spot is the spot of the tile.
     * @param corner is the corner of the tile.
     * @return true if the four tiles are placed and show fields in the corner.
     */
    public boolean isFieldJunction(GridSpot spot, GridDirection corner) {
        if (!GridDirection.indirectNeighbors().contains(corner) || spot.isFree() || spot.getTile().getTerrain(corner) != TerrainType.FIELDS) {
            return false;
        }
        int[][] offsets = {{corner.getX(), 0}, {0, corner.getY()}, {corner.getX(), corner.getY()}};
        for (int[] offset : offsets) {
            int x = spot.getX() + offset[0];
            int y = spot.getY() + offset[1];
            if (!isOnGrid(x, y) || spots[x][y].isFree()) {
                return false;
            }
            GridDirection neighborCorner = GridDirection.of(corner.getX() - 2 * offset[0], corner.getY() - 2 * offset[1]); // the same point
            if (spots[x][y].getTile().getTerrain(neighborCorner) != TerrainType.FIELDS) {
                return false;
            }
        }
        return true;
    }

    /**
     * Checks whether there is a hole on the grid, which is a free spot with a tile on each of its sides. The abbey is
     * placed in holes.
     * @return true if there is a hole.
     */
    public boolean hasHole() {
        for (int x = 1; x < width - 1; x++) {
            for (int y = 1; y < height - 1; y++) {
                if (spots[x][y].isHole()) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Returns the features a wagon can move to from a tile: the unoccupied, incomplete roads, castles and monasteries on
     * the tile itself and on the eight tiles around it, as far as the tile holds no meeple already. A feature that runs
     * through a tile is listed once for that tile.
     * @param from is the spot of the tile the wagon stood on.
     * @param settings are the game settings, which tell the terrains meeples can be placed on.
     * @return the targets, ordered from the tile of the wagon outwards.
     */
    public List<WagonTarget> getWagonTargets(GridSpot from, GameSettings settings) {
        List<WagonTarget> targets = new ArrayList<>();
        addWagonTargets(from, settings, targets);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                int x = from.getX() + dx;
                int y = from.getY() + dy;
                if ((dx != 0 || dy != 0) && isOnGrid(x, y)) {
                    addWagonTargets(spots[x][y], settings, targets);
                }
            }
        }
        return targets;
    }

    private void addWagonTargets(GridSpot spot, GameSettings settings, List<WagonTarget> targets) {
        if (spot.isFree() || spot.getTile().hasMeeple()) {
            return;
        }
        Tile tile = spot.getTile();
        List<GridDirection> chosen = new ArrayList<>();
        for (GridDirection position : GridDirection.values()) {
            TerrainType terrain = tile.getTerrain(position);
            boolean wagonTerrain = terrain == TerrainType.ROAD || terrain == TerrainType.CASTLE || terrain == TerrainType.MONASTERY;
            if (wagonTerrain && tile.hasMeepleSpot(position) && settings.getMeepleRule(terrain)
                    && chosen.stream().noneMatch(it -> tile.hasConnection(it, position))) {
                GridPattern pattern = spot.createPattern(position);
                if (!pattern.isComplete() && pattern.isNotOccupied()) {
                    chosen.add(position);
                    targets.add(new WagonTarget(spot.getX(), spot.getY(), position));
                }
            }
        }
    }

    /**
     * Checks whether the grid is full.
     * @return true if full.
     */
    public boolean isFull() {
        for (int x = 0; x < width; x++) {
            for (int y = 0; y < height; y++) {
                if (spots[x][y].isFree()) {
                    return false; // grid is not full if one position is free
                }
            }
        }
        return true;
    }

    /**
     * Tries to place a tile on a spot on the grid.
     * @param x is the x coordinate
     * @param y is the y coordinate
     * @param tile is the tile to place
     * @return true if it was successful, false if spot is occupied.
     */
    public boolean place(int x, int y, Tile tile) {
        checkParameters(x, y);
        checkParameters(tile);
        return spots[x][y].place(tile, allowEnclaves);
    }

    /**
     * Checks whether a tile fits somewhere on the grid in some rotation. The tile itself is not turned.
     * @param tile is the tile.
     * @return true if there is a free spot and a rotation where it can be placed.
     */
    public boolean canPlace(Tile tile) {
        checkParameters(tile);
        Tile probe = new Tile(tile.getType());
        for (TileRotation rotation : probe.getPossibleRotations()) {
            probe.rotateTo(rotation);
            for (GridSpot[] column : spots) {
                for (GridSpot spot : column) {
                    if (spot.isPlaceable(probe, allowEnclaves)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private void checkParameters(GridSpot spot) {
        if (spot == null) {
            throw new IllegalArgumentException("Spot can't be null!");
        }
        if (!spots[spot.getX()][spot.getY()].equals(spot)) {
            throw new IllegalArgumentException("Spot is not on the grid!");
        }
    }

    /**
     * Error checker method for other methods in this class. It just checks whether specific coordinates are on the grid and
     * throws an error if not.
     * @param x is the x coordinate
     * @param y is the y coordinate
     */
    private void checkParameters(int x, int y) {
        if (!isOnGrid(x, y)) {
            throw new IllegalArgumentException("tile coordinates are out of grid: x=" + x + " & y=" + y);
        }
    }

    /**
     * Error checker method for other methods in this class. It just checks whether specific tile is not null.
     * @param tile the tile to check
     */
    private void checkParameters(Tile tile) {
        if (tile == null) {
            throw new IllegalArgumentException("Tile can't be null.");
        }
        if (tile.getType() == TileType.Null) {
            throw new IllegalArgumentException("Tile from type TileType.Null can't be placed.");
        }
    }

    // method tries to find a path of free grid spaces to the grid border.
    private boolean findBoundary(GridSpot spot, GridDirection direction, boolean[][] visitedPositions) {
        int newX = direction.getX() + spot.getX(); // get coordinates
        int newY = direction.getY() + spot.getY(); // of free space
        if (!isOnGrid(newX, newY)) { // if not on grid
            return true; // found boundary
        }
        if (spots[newX][newY].isFree() && !visitedPositions[newX][newY]) { // if not visited
            visitedPositions[newX][newY] = true; // mark as visited
            for (GridDirection newDirection : GridDirection.directNeighbors()) { // recursion
                if (findBoundary(spots[newX][newY], newDirection, visitedPositions)) {
                    return true; // found boundary
                }
            }
        }
        return false; // has not found boundary
    }

    private List<GridSpot> getNeighbors(GridSpot spot, GridDirection direction) {
        return getNeighbors(spot, false, List.of(direction));
    }

    /**
     * Method checks for patterns on a specific grid spot if it is occupied, on its direct neighbors, on the monasteries of
     * its indirect (diagonal) neighbors, and on all tiles of the castles touching the spot, since the fields adjacent to a
     * castle score more once it is completed.
     * @param spot is the spot to be checked.
     * @return the list of the patterns.
     */
    private Collection<GridPattern> getLocalPatterns(GridSpot spot) {
        Collection<GridPattern> gridPatterns = new ArrayList<>();
        if (spot.isOccupied()) {
            gridPatterns.addAll(spot.createPatternList());
        }
        for (GridSpot neighbor : getNeighbors(spot, false, GridDirection.directNeighbors())) {
            gridPatterns.addAll(neighbor.createPatternList());
        }
        // a monastery also scores diagonal tiles, which the direct neighbors miss while both spots between are free!
        getNeighbors(spot, false, GridDirection.indirectNeighbors()).forEach(it -> GridSpot.addPatternIfMonastery(it, gridPatterns));
        List<GridPattern> castles = gridPatterns.stream().filter(it -> it.getType() == TerrainType.CASTLE && it.isTouching(spot)).toList();
        for (GridPattern castle : castles) {
            for (GridSpot castleSpot : castle.containedSpots) {
                gridPatterns.addAll(castleSpot.createPatternList()); // fields next to the castle, other patterns stay so their tags get removed!
            }
        }
        gridPatterns.forEach(GridPattern::removeTileTags); // VERY IMPORTANT!
        return gridPatterns; // get patterns.
    }

    /**
     * Checks whether specific coordinates are on the grid.
     * @param x is the x coordinate
     * @param y is the y coordinate
     * @return true if it is on the grid.
     */
    private boolean isOnGrid(int x, int y) {
        return x >= 0 && x < width && y >= 0 && y < height;
    }

    private List<ZeroSumMove> movesForGridSpot(Player player, GridSpot spot, Tile originalTile, GameSettings settings,
            Map<GridSpot, Collection<GridPattern>> freeSpotPatternsBySpot, PatternPotential potential, Map<GridSpot, Double> potentialBySpot) {
        if (!spot.isPlaceable(originalTile, allowEnclaves)) {
            return List.of();
        }
        List<ZeroSumMove> possibleMoves = new ArrayList<>();
        Collection<GridPattern> freeSpotPatterns = freeSpotPatternsBySpot.computeIfAbsent(spot, this::getLocalPatterns);
        double before = potentialBySpot.computeIfAbsent(spot, _ -> potential.of(freeSpotPatterns, player)); // while the spot is free
        TemporaryTile tile = new TemporaryTile(originalTile, originalTile.getRotation());
        spot.place(tile, allowEnclaves);
        Collection<GridPattern> placedTilePatterns = getLocalPatterns(spot);
        possibleMoves.add(
                new ZeroSumMove(tile, null, MeepleKind.STANDARD, null, player, settings, freeSpotPatterns, placedTilePatterns, potential, before));
        if (player.canPlaceMeeple()) {
            for (GridDirection position : GridDirection.values()) {
                if (tile.hasMeepleSpot(position) && settings.getMeepleRule(tile.getTerrain(position))) {
                    GridPattern joinedPattern = spot.createPattern(position);
                    if (joinedPattern.allowsPlacingMeeple(player, settings)) {
                        possibleMoves.add(new ZeroSumMove(tile, position, MeepleKind.STANDARD, joinedPattern, player, settings, freeSpotPatterns,
                                placedTilePatterns, potential, before));
                        if (player.hasSpecialMeeple(MeepleKind.MAYOR) && tile.getTerrain(position) == TerrainType.CASTLE) {
                            possibleMoves.add(new ZeroSumMove(tile, position, MeepleKind.MAYOR, joinedPattern, player, settings, freeSpotPatterns,
                                    placedTilePatterns, potential, before));
                        }
                        if (player.hasSpecialMeeple(MeepleKind.WAGON) && tile.getTerrain(position) != TerrainType.FIELDS) {
                            possibleMoves.add(new ZeroSumMove(tile, position, MeepleKind.WAGON, joinedPattern, player, settings, freeSpotPatterns,
                                    placedTilePatterns, potential, before));
                        }
                    }
                    if (player.hasSpecialMeeple(MeepleKind.BARN) && tile.allowsPlacingMeeple(position, player, MeepleKind.BARN, settings)) {
                        possibleMoves.add(new ZeroSumMove(tile, position, MeepleKind.BARN, joinedPattern, player, settings, freeSpotPatterns,
                                placedTilePatterns, potential, before));
                    }
                }
            }
        }
        spot.removeTile();
        return possibleMoves;
    }

    /**
     * Places a specific tile in the middle of the grid.
     * @param tileType is the type of that specific tile.
     */
    private void placeFoundation(TileType tileType) {
        int centerX = (width - 1) / 2;
        int centerY = (height - 1) / 2;
        foundation = spots[centerX][centerY];
        foundation.forcePlacement(new Tile(tileType));
    }
}