package carcassonne.model.ai;

import java.util.Collection;

import carcassonne.model.Player;
import carcassonne.model.grid.CastleAndRoadPattern;
import carcassonne.model.grid.GridPattern;
import carcassonne.model.terrain.TerrainType;

/**
 * Values the goods tokens of Traders and Builders: the player who completes a castle takes its tokens, so a move that
 * completes a castle gains a fixed number of points per token.
 */
public class GoodsPotential implements PatternPotential {
    private final double pointsPerToken;

    /**
     * Creates the estimate.
     * @param pointsPerToken is what a token is worth, as zero-sum points.
     */
    public GoodsPotential(double pointsPerToken) {
        this.pointsPerToken = pointsPerToken;
    }

    @Override
    public double of(Collection<GridPattern> patterns, Player actingPlayer) {
        double tokens = 0;
        for (GridPattern pattern : patterns) {
            if (pattern instanceof CastleAndRoadPattern castle && castle.getType() == TerrainType.CASTLE && castle.isComplete()) {
                tokens += castle.getGoods().values().stream().mapToInt(Integer::intValue).sum();
            }
        }
        return tokens * pointsPerToken;
    }
}
