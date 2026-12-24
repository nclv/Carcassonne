package carcassonne.model.grid;

import carcassonne.model.Meeple;
import carcassonne.model.terrain.TerrainType;
import carcassonne.model.tile.TileMark;

/**
 * @author Timur Saglam
 */
public class CastleAndRoadPattern extends GridPattern { // TODO (MEDIUM) [STYLE] use subclasses to make constructors generic (factory?)
    private static final int UNFINISHED_CASTLE_DIVISOR = 2;
    private static final int INN_MULTIPLIER = 2;
    private static final int CATHEDRAL_MULTIPLIER = 3;
    private boolean inn;
    private boolean cathedral;
    private final boolean legacyScoring;

    /**
     * Public constructor for creating road and monastery patterns.
     * @param startingSpot is the starting spot of the pattern.
     * @param startingDirection is the starting direction of the pattern.
     * @param patternType is the type of the pattern.
     */
    public CastleAndRoadPattern(GridSpot startingSpot, GridDirection startingDirection, TerrainType patternType) {
        super(patternType, patternType == TerrainType.CASTLE ? 2 : 1);
        checkArgs(startingSpot, startingDirection, patternType);
        legacyScoring = startingSpot.getGrid().isLegacyInnsAndCathedrals();
        startingSpot.setTag(startingDirection, this); // initial tag
        add(startingSpot); // initial tile
        complete = buildPattern(startingSpot, startingDirection); // recursive algorithm.
        if (patternType == TerrainType.CASTLE) {
            int emblems = getEmblemCount();
            getMeepleList().stream().filter(Meeple::isMayor).forEach(it -> addStrength(it.getOwner(), emblems));
        }
    }

    /**
     * Returns the number of emblems of the tiles of this pattern, which is the strength of a mayor.
     * @return the number of emblems.
     */
    public int getEmblemCount() {
        return containedSpots.stream().mapToInt(it -> it.getTile().getEmblems()).sum();
    }

    /**
     * Forgets this castle on all of its spots, as it is not complete anymore once one of its tiles is removed.
     */
    void forgetOnSpots() {
        for (GridSpot spot : containedSpots) {
            spot.forgetCompleteCastle(this);
        }
    }

    /**
     * Remembers this complete castle on all of its spots, so it is not built again. Needs the tags of this castle, so it
     * must be called before they are removed.
     */
    void rememberOnSpots() {
        for (GridSpot spot : containedSpots) {
            for (GridDirection position : GridDirection.values()) {
                if (spot.isIndirectlyTaggedBy(position, this)) { // a tile can hold several castles!
                    spot.rememberCompleteCastle(position, this);
                }
            }
        }
    }

    @Override
    public int getPatternScore() {
        int baseScore = super.getPatternScore();
        if (patternType == TerrainType.ROAD && inn) {
            if (complete) {
                return baseScore * INN_MULTIPLIER;
            }
            return legacyScoring ? 0 : baseScore; // the third edition scores an unfinished road with an inn as usual
        }
        if (patternType == TerrainType.CASTLE) {
            int emblems = getEmblemCount();
            baseScore += emblems * scoreMultiplier;
            if (cathedral && complete) {
                return (getSize() + emblems) * CATHEDRAL_MULTIPLIER;
            }
            if (!complete) {
                baseScore /= UNFINISHED_CASTLE_DIVISOR;
                return cathedral && legacyScoring ? 0 : baseScore;
            }
        }
        return baseScore;
    }

    private boolean buildPattern(GridSpot spot, GridDirection startingPoint) {
        boolean isClosed = true;
        cathedral |= patternType == TerrainType.CASTLE && spot.getTile().getType().hasMark(TileMark.CATHEDRAL);
        for (GridDirection direction : GridDirection.directNeighbors()) { // for every side
            if (spot.getTile().hasConnection(startingPoint, direction)) { // if is connected side
                inn |= patternType == TerrainType.ROAD && spot.getTile().hasInnAt(direction);
                GridSpot neighbor = spot.getGrid().getNeighbor(spot, direction); // get the neighbor
                if (neighbor == null) { // if it has no neighbor
                    isClosed = false; // open side, can't be finished pattern.
                } else { // continue on neighbors
                    isClosed &= checkNeighbor(spot, neighbor, direction);
                }
            }
        }
        return isClosed;
    }

    private void checkArgs(GridSpot spot, GridDirection direction, TerrainType terrain) {
        if (terrain != TerrainType.CASTLE && terrain != TerrainType.ROAD) {
            throw new IllegalArgumentException("Can only create CastleAndRoadPatterns from type castle or road");
        }
        checkArgs(spot, direction);
    }

    private boolean checkNeighbor(GridSpot startingTile, GridSpot neighbor, GridDirection direction) {
        if (neighbor.getTile().isAbbey()) {
            return true; // the abbey closes the side but is not part of the feature
        }
        GridDirection oppositeDirection = direction.opposite();
        if (!neighbor.isIndirectlyTaggedBy(oppositeDirection, this)) { // if neighbor not visited yet
            startingTile.setTag(direction, this);
            neighbor.setTag(oppositeDirection, this); // mark as visited
            add(neighbor); // add to pattern
            return buildPattern(neighbor, oppositeDirection);
        }
        return true;
    }
}
