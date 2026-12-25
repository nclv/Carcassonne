package carcassonne.model.terrain;

import static carcassonne.model.grid.GridDirection.CENTER;
import static carcassonne.model.grid.GridDirection.EAST;
import static carcassonne.model.grid.GridDirection.NORTH;
import static carcassonne.model.grid.GridDirection.NORTH_EAST;
import static carcassonne.model.grid.GridDirection.NORTH_WEST;
import static carcassonne.model.grid.GridDirection.SOUTH;
import static carcassonne.model.grid.GridDirection.SOUTH_EAST;
import static carcassonne.model.grid.GridDirection.SOUTH_WEST;
import static carcassonne.model.grid.GridDirection.WEST;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import carcassonne.model.grid.GridDirection;
import carcassonne.model.tile.TileLinks;
import carcassonne.model.tile.TileMark;
import carcassonne.model.tile.TileType;

/**
 * Represents the terrain information of a single tile. It consists out of nine different terrain types, one for each
 * grid direction. Every other property, such as the meeple spots and connections between positions, is computed from
 * that information.
 * @author Timur Saglam
 */
public class TileTerrain {
    private Set<GridDirection> meepleSpots;
    private final Map<GridDirection, TerrainType> terrain;
    private final Boolean[][] cachedConnections; // the AI checks connections very often, null until first checked!
    private final boolean castleEntries;
    private final List<Set<GridDirection>> groups; // positions that belong together whatever the terrain says, see TileLinks

    /**
     * Creates a terrain instance with nine terrain types.
     * @param type is the tile type of the terrain.
     */
    public TileTerrain(TileType type) {
        terrain = new EnumMap<>(GridDirection.class);
        cachedConnections = new Boolean[GridDirection.values().length][GridDirection.values().length];
        castleEntries = type.hasMark(TileMark.CASTLE_ENTRIES);
        groups = new ArrayList<>();
        TileLinks.groupsOf(type).forEach(it -> groups.add(EnumSet.copyOf(it)));
        for (int i = 0; i < GridDirection.values().length; i++) {
            terrain.put(GridDirection.values()[i], type.getTerrain()[i]);
        }
        createMeepleSpots();
    }

    /**
     * return the terrain type on the tile in the specific direction.
     * @param direction is the specific direction.
     * @return the terrain type, or null if the direction is not mapped.
     */
    public TerrainType at(GridDirection direction) {
        if (terrain.containsKey(direction)) {
            return terrain.get(direction);
        }
        throw new IllegalArgumentException("TileTerrain not defined at " + direction);
    }

    /**
     * Returns a set of grid directions, where meeples can be placed on this terrain.
     * @return the set of meeple spots.
     */
    public Set<GridDirection> getMeepleSpots() {
        return meepleSpots;
    }

    /**
     * Checks whether two parts of a tile are connected through same terrain.
     * @param from is the part to check from.
     * @param towards is the terrain to check to.
     * @return true if connected, false if not.
     */
    public final boolean isConnected(GridDirection from, GridDirection towards) {
        Boolean connected = cachedConnections[from.ordinal()][towards.ordinal()];
        if (connected == null) {
            connected = computeConnection(from, towards);
            cachedConnections[from.ordinal()][towards.ordinal()] = connected;
        }
        return connected;
    }

    /**
     * Turns a tile 90 degree to the left.
     */
    public void rotateLeft() {
        rotate(List.of(NORTH, WEST, SOUTH, EAST));
        rotate(List.of(NORTH_EAST, NORTH_WEST, SOUTH_WEST, SOUTH_EAST));
    }

    /**
     * Turns a tile 90 degree to the right.
     */
    public void rotateRight() {
        rotate(GridDirection.directNeighbors());
        rotate(GridDirection.indirectNeighbors());
    }

    /**
     * Computes whether two parts of a tile are connected through same terrain.
     * @param from is the part to check from.
     * @param towards is the part to check to.
     * @return true if connected, false if not.
     */
    private boolean computeConnection(GridDirection from, GridDirection towards) {
        Set<GridDirection> fromGroup = groupOf(from);
        Set<GridDirection> towardsGroup = groupOf(towards);
        if (fromGroup != null && towardsGroup != null) {
            return fromGroup == towardsGroup; // the groups of the tile type decide
        }
        if (isDirectConnected(from, towards) || from != CENTER && towards != CENTER && isIndirectConnected(from, towards)) {
            return true; // is not from or to middle but indirectly connected (counter)clockwise
        }
        if (terrain.get(from) == TerrainType.FIELDS && terrain.get(towards) == TerrainType.FIELDS) {
            return isImplicitlyConnected(from, towards); // is connected through implicit terrain information
        }
        return false;
    }

    /**
     * Creates the list of positions on the tile where a meeple can be placed.
     */
    private void createMeepleSpots() {
        meepleSpots = new HashSet<>();
        for (GridDirection position : GridDirection.values()) { // for every spot
            if (terrain.get(position) != TerrainType.OTHER && terrain.get(position) != TerrainType.RIVER) { // if not checked
                createMeepleSpot(position);
            }
        }
        keepOneSpotPerGroup();
        removeRedundantSpots(GridDirection.directNeighbors(), false); // merge to top, right, bottom, and left
        removeRedundantSpots(GridDirection.indirectNeighbors(), true); // merge to the corners and add already removed anchors
        removeRedundantSpots(GridDirection.directNeighbors(), true); // merge one more time
    }

    /**
     * Creates a single meeple spot.
     */
    private void createMeepleSpot(GridDirection position) {
        List<GridDirection> connectedPositions = Stream.of(GridDirection.values()).filter(it -> isConnected(position, it)).toList();
        int sumX = 0;
        int sumY = 0;
        for (GridDirection connectedPosition : connectedPositions) {
            sumX += connectedPosition.getX(); // sum up coordinate weights to calculate the center
            sumY += connectedPosition.getY();
        }
        GridDirection center = GridDirection.values2D()[(int) Math.round(sumX / 3.0) + 1][(int) Math.round(sumY / 3.0) + 1];
        if (isConnected(center, position)) {
            meepleSpots.add(center); // add the geometrical pattern center
        } else {
            meepleSpots.add(position); // just add the original position
        }
    }

    /**
     * Returns the group of the tile type that has a position, or null if the position is in no group.
     */
    private Set<GridDirection> groupOf(GridDirection position) {
        for (Set<GridDirection> group : groups) {
            if (group.contains(position)) {
                return group;
            }
        }
        return null;
    }

    /**
     * A group is one feature, so only one of its positions needs a meeple spot, which is the first one.
     */
    private void keepOneSpotPerGroup() {
        for (Set<GridDirection> group : groups) {
            boolean found = false;
            for (GridDirection position : group) { // the groups are enum sets, so this is in the order of the positions
                if (meepleSpots.contains(position)) {
                    if (found) {
                        meepleSpots.remove(position);
                    }
                    found = true;
                }
            }
        }
    }

    /**
     * Checks if the directions are directly connected through the middle
     */
    private boolean isDirectConnected(GridDirection from, GridDirection towards) {
        TerrainType middle = terrain.get(CENTER);
        return terrain.get(from) == middle && terrain.get(towards) == middle;
    }

    /**
     * Checks if the directions are connected clockwise or counter-clockwise around the tile.
     */
    private boolean isIndirectConnected(GridDirection from, GridDirection towards) {
        boolean connected = false;
        for (RotationDirection side : RotationDirection.values()) { // for left and right
            connected |= isIndirectConnected(from, towards, side);
        }
        return connected;
    }

    /**
     * Checks for indirect connection through the specified side from a specific start to a specific destination.
     */
    private boolean isIndirectConnected(GridDirection from, GridDirection towards, RotationDirection side) {
        GridDirection current = from;
        GridDirection next;
        while (current != towards) { // while not at destination:
            next = current.nextDirectionTo(side); // get the next direction
            if (terrain.get(current) != terrain.get(next)) {
                return false; // check if still connected
            }
            current = next; // set new current
        }
        return true; // found connection from start to destination.
    }

    /**
     * Checks for implicit connection, which means connection that is only implicitly represented through the terrain, e.g.
     * because a road does not end in a castle because it passes through the tile.
     */
    private boolean isImplicitlyConnected(GridDirection from, GridDirection towards) {
        boolean connected = false;
        for (GridDirection direction : Arrays.asList(from, towards)) { // for both directions
            GridDirection other = from == direction ? towards : from;
            for (GridDirection corner : GridDirection.indirectNeighbors()) { // for every connected corner:
                if (isDirectConnected(direction, corner) || isIndirectConnected(direction, corner)) { // if connected to corner
                    for (RotationDirection side : RotationDirection.values()) { // to the left and right
                        connected |= isImplicitlyConnected(corner, other, side); // check corner to corner connection
                    }
                }
            }
        }
        return connected;
    }

    /**
     * Checks for implicit connection in a specific direction.
     */
    private boolean isImplicitlyConnected(GridDirection from, GridDirection towards, RotationDirection side) {
        if (from == towards) {
            return true; // is connected
        }
        GridDirection inBetween = from.nextDirectionTo(side); // between this and next corner
        GridDirection nextCorner = inBetween.nextDirectionTo(side); // next corner
        if (hasNoCastleEntry(inBetween)) {
            return isImplicitlyConnected(nextCorner, towards, side);
        }
        return false;
    }

    /**
     * removes redundant meeple spots and optionally adds anchor spots.
     */
    private void removeRedundantSpots(List<GridDirection> anchorDirections, boolean addAnchor) {
        List<GridDirection> removalList = new LinkedList<>();
        for (GridDirection anchor : anchorDirections) {
            GridDirection left = anchor.nextDirectionTo(RotationDirection.LEFT);
            GridDirection right = anchor.nextDirectionTo(RotationDirection.RIGHT);
            if (terrain.get(anchor) == terrain.get(left) && terrain.get(anchor) == terrain.get(right) && meepleSpots.contains(left)
                    && meepleSpots.contains(right)) {
                removalList.add(left);
                removalList.add(right);
                if (addAnchor && !isConnected(anchor, CENTER)) {
                    meepleSpots.add(anchor);
                }
            }
        }
        removalList.forEach(meepleSpots::remove);
    }

    /**
     * Checks whether this tile terrain has a street passing through the center of the tile. This means the middle is of
     * terrain street and is connected to at least two other sides.
     */
    private boolean hasPassingStreet() {
        TerrainType middle = terrain.get(CENTER);
        return (middle == TerrainType.ROAD || middle == TerrainType.RIVER)
                && GridDirection.tilePositions().stream().filter(it -> isDirectConnected(CENTER, it)).count() > 2;
    }

    /**
     * Checks whether the tile terrain has a castle entry towards a specified castle position. This means no street ending
     * towards it.
     */
    private boolean hasNoCastleEntry(GridDirection castlePosition) {
        return !castleEntries && terrain.get(castlePosition) == TerrainType.CASTLE
                && (terrain.get(CENTER) == TerrainType.OTHER || hasPassingStreet());
    }

    // moves the positions of a group like rotate(...) moves the terrain: each direction takes the place of the next one in
    // the list.
    private Set<GridDirection> rotated(Set<GridDirection> group, List<GridDirection> directions) {
        Set<GridDirection> result = EnumSet.noneOf(GridDirection.class);
        for (GridDirection position : group) {
            int index = directions.indexOf(position);
            result.add(index < 0 ? position : directions.get((index + 1) % directions.size()));
        }
        return result;
    }

    /**
     * Rotates the terrain at the specified directions clockwise.
     * @param directions are the specified directions.
     */
    private void rotate(List<GridDirection> directions) {
        TerrainType temporary = terrain.get(directions.getLast()); // get last one
        for (GridDirection direction : directions) { // rotate terrain through temporary:
            temporary = terrain.put(direction, temporary);
        }
        groups.replaceAll(group -> rotated(group, directions));
        for (Boolean[] row : cachedConnections) {
            Arrays.fill(row, null); // connections changed with the terrain!
        }
        createMeepleSpots();
    }
}
