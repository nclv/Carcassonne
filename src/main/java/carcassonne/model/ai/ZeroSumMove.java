package carcassonne.model.ai;

import static carcassonne.model.terrain.TerrainType.FIELDS;

import java.util.Collection;
import java.util.List;

import carcassonne.model.MeepleKind;
import carcassonne.model.Player;
import carcassonne.model.grid.GridDirection;
import carcassonne.model.grid.GridPattern;
import carcassonne.model.grid.GridSpot;
import carcassonne.settings.GameSettings;

/**
 * Represents a single move of a player which is valued according to the immediate value of the single move when
 * modeling the Carcassonne move as a zero-sum game.
 * @author Timur Saglam
 */
public class ZeroSumMove extends AbstractCarcassonneMove {

    private final Collection<GridPattern> freeSpotPatterns;
    private final Collection<GridPattern> placedTilePatterns;
    private final GridPattern joinedPattern;
    private final MeepleKind evaluatedKind;
    private final PatternPotential potentialModel;
    private final double potentialBefore;
    private double potential;

    /**
     * Creates the move. Does not check if the move is legal.
     * @param tile is the tile placed in the move. Needs to be assigned to a {@link GridSpot}.
     * @param meeplePosition is the position on which the meeple is placed on the tile.
     * @param joinedPattern is the pattern the meeple joins, without the meeple, or null if no meeple is placed.
     * @param actingPlayer is the player that is executing the move.
     * @param settings are the game settings.
     * @param freeSpotPatterns are the local patterns of the spot before the tile was placed.
     * @param placedTilePatterns are the local patterns of the spot after the tile was placed, without a meeple.
     */
    public ZeroSumMove(TemporaryTile tile, GridDirection meeplePosition, GridPattern joinedPattern, Player actingPlayer, GameSettings settings,
            Collection<GridPattern> freeSpotPatterns, Collection<GridPattern> placedTilePatterns) {
        this(tile, meeplePosition, MeepleKind.STANDARD, joinedPattern, actingPlayer, settings, freeSpotPatterns, placedTilePatterns);
    }

    /**
     * Creates the move with a meeple of any kind. Does not check if the move is legal.
     * @param tile is the tile placed in the move. Needs to be assigned to a {@link GridSpot}.
     * @param meeplePosition is the position on which the meeple is placed on the tile.
     * @param kind is the kind of the meeple, which the value of the move depends on.
     * @param joinedPattern is the pattern the meeple joins, without the meeple, or null if no meeple is placed.
     * @param actingPlayer is the player that is executing the move.
     * @param settings are the game settings.
     * @param freeSpotPatterns are the local patterns of the spot before the tile was placed.
     * @param placedTilePatterns are the local patterns of the spot after the tile was placed, without a meeple.
     */
    public ZeroSumMove(TemporaryTile tile, GridDirection meeplePosition, MeepleKind kind, GridPattern joinedPattern, Player actingPlayer,
            GameSettings settings, Collection<GridPattern> freeSpotPatterns, Collection<GridPattern> placedTilePatterns) {
        this(tile, meeplePosition, kind, joinedPattern, actingPlayer, settings, freeSpotPatterns, placedTilePatterns, PatternPotential.NONE, 0);
    }

    /**
     * Creates the move with a meeple of any kind and with an estimate of the points that the patterns score in the future.
     * Does not check if the move is legal.
     * @param tile is the tile placed in the move. Needs to be assigned to a {@link GridSpot}.
     * @param meeplePosition is the position on which the meeple is placed on the tile.
     * @param kind is the kind of the meeple, which the value of the move depends on.
     * @param joinedPattern is the pattern the meeple joins, without the meeple, or null if no meeple is placed.
     * @param actingPlayer is the player that is executing the move.
     * @param settings are the game settings.
     * @param freeSpotPatterns are the local patterns of the spot before the tile was placed.
     * @param placedTilePatterns are the local patterns of the spot after the tile was placed, without a meeple.
     * @param potentialModel estimates the future points of patterns while the tile is placed.
     * @param potentialBefore is the estimate for the free spot patterns, made before the tile was placed.
     */
    public ZeroSumMove(TemporaryTile tile, GridDirection meeplePosition, MeepleKind kind, GridPattern joinedPattern, Player actingPlayer,
            GameSettings settings, Collection<GridPattern> freeSpotPatterns, Collection<GridPattern> placedTilePatterns,
            PatternPotential potentialModel, double potentialBefore) {
        this.freeSpotPatterns = freeSpotPatterns;
        this.placedTilePatterns = placedTilePatterns;
        this.joinedPattern = joinedPattern;
        this.potentialModel = potentialModel;
        this.potentialBefore = potentialBefore;
        evaluatedKind = kind;
        super(tile, meeplePosition, actingPlayer, settings); // calculates the value, so the fields are assigned first!
        setMeepleKind(kind);
    }

    /**
     * Creates the move without a meeple placement. Does not check if the move is legal.
     * @param tile is the tile placed in the move. Needs to be assigned to a {@link GridSpot}.
     * @param actingPlayer is the player that is executing the move.
     * @param settings are the game settings.
     * @param freeSpotPatterns are the local patterns of the spot before the tile was placed.
     * @param placedTilePatterns are the local patterns of the spot after the tile was placed, without a meeple.
     */
    public ZeroSumMove(TemporaryTile tile, Player actingPlayer, GameSettings settings, Collection<GridPattern> freeSpotPatterns,
            Collection<GridPattern> placedTilePatterns) {
        this(tile, null, null, actingPlayer, settings, freeSpotPatterns, placedTilePatterns);
    }

    @Override
    protected double calculateValue() {
        double value = score(placedTilePatterns) - score(freeSpotPatterns);
        double potentialAfter = potentialModel.of(placedTilePatterns, actingPlayer);
        fieldValue = fieldScore(placedTilePatterns) - fieldScore(freeSpotPatterns);
        gainedMeeples = calculateEmployedMeeples(freeSpotPatterns) - calculateEmployedMeeples(placedTilePatterns);
        if (involvesMeeplePlacement()) { // the meeple only changes the pattern it joins!
            List<GridPattern> joinedWithoutMeeple = List.of(joinedPattern);
            tile.placeMeeple(actingPlayer, meeplePosition, new TemporaryMeeple(actingPlayer, evaluatedKind), settings);
            List<GridPattern> joinedWithMeeple = List.of(gridSpot.createPattern(meeplePosition));
            tile.removeMeeple();
            potentialAfter += potentialModel.of(joinedWithMeeple, actingPlayer) - potentialModel.of(joinedWithoutMeeple, actingPlayer);
            value += score(joinedWithMeeple) - score(joinedWithoutMeeple);
            fieldValue += fieldScore(joinedWithMeeple) - fieldScore(joinedWithoutMeeple);
            gainedMeeples -= calculateEmployedMeeples(joinedWithMeeple) - calculateEmployedMeeples(joinedWithoutMeeple);
            if (evaluatedKind.isSpecial()) {
                gainedMeeples++; // a special meeple does not use up a standard meeple
            }
        }
        potential = potentialAfter - potentialBefore;
        return value;
    }

    /**
     * Returns the change of the expected future points of the patterns the move touches, which is zero if no estimate was
     * given. It comes on top of the value, which only counts the points the patterns score now.
     * @return the expected zero-sum points the move adds in the future.
     */
    public double getPotential() {
        return potential;
    }

    private double score(Collection<GridPattern> patterns) {
        return patterns.stream().mapToInt(this::zeroSumScore).sum();
    }

    private double fieldScore(Collection<GridPattern> patterns) {
        return patterns.stream().filter(it -> it.getType() == FIELDS).mapToInt(this::zeroSumScore).sum();
    }

    private int zeroSumScore(GridPattern pattern) {
        int score = pattern.getScoreFor(actingPlayer); // acting players gain
        for (Player dominantPlayer : pattern.getDominantPlayers()) {
            if (dominantPlayer != actingPlayer) {
                score -= pattern.getScoreFor(dominantPlayer); // other players gain = acting players loss
            }
        }
        return score;
    }
}
