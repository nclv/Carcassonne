package carcassonne;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collection;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import carcassonne.model.Player;
import carcassonne.model.ai.CompletionOdds;
import carcassonne.model.ai.PatternPotential;
import carcassonne.model.ai.ZeroSumMove;
import carcassonne.model.terrain.TerrainType;
import carcassonne.model.tile.Tile;
import carcassonne.model.tile.TileDistribution;
import carcassonne.model.tile.TileRotation;
import carcassonne.model.tile.TileStack;
import carcassonne.model.tile.TileType;

/**
 * Tests for the estimate of the points that unfinished patterns score in the future.
 */
class CompletionOddsTest extends CarcassonneTest {
    private static final double DELTA = 1e-9;

    @Test
    @DisplayName("A free spot that none of the remaining tiles fits is never filled")
    void testSpotWithoutFittingTiles() {
        game.newRound(2, 3, 3);
        CompletionOdds odds = new CompletionOdds(stackOf(TileType.Monastery, 4), 2);

        assertEquals(0, odds.oddsToFill(game.getGrid().getSpot(1, 0)), DELTA, "No monastery tile fits to the castle of the starting tile!");
    }

    @Test
    @DisplayName("Every remaining tile that fits gives each player one chance to fill the spot")
    void testSpotWithFittingTiles() {
        game.newRound(2, 3, 3);

        CompletionOdds twoPlayers = new CompletionOdds(stackOf(TileType.CastleWall, 4), 2);
        CompletionOdds threePlayers = new CompletionOdds(stackOf(TileType.CastleWall, 4), 3);

        assertEquals(1 - Math.pow(0.5, 4), twoPlayers.oddsToFill(game.getGrid().getSpot(1, 0)), DELTA);
        assertEquals(1 - Math.pow(2.0 / 3, 4), threePlayers.oddsToFill(game.getGrid().getSpot(1, 0)), DELTA);
        assertEquals(0, twoPlayers.oddsToFill(game.getGrid().getSpot(2, 1)), DELTA, "A wall tile has no road for the road of the starting tile!");
    }

    @Test
    @DisplayName("A pattern at the border of the grid is never completed")
    void testBlockedPattern() {
        game.newRound(2, 3, 3);
        CompletionOdds odds = new CompletionOdds(stackOf(TileType.CastleWall, 4), 2);
        Player player = game.getRound().getPlayer(0);

        ZeroSumMove move = findMove(TileType.CastleCenter, TileRotation.UP, 1, 0, TerrainType.CASTLE, player, odds); // the castle reaches the border

        assertEquals(0, move.getPotential(), DELTA, "A castle that faces the border cannot be completed!");
    }

    @Test
    @DisplayName("A likely completion adds 80% of the points that it would add to the own castle")
    void testPotentialOfOwnCastle() {
        game.newRound(2, 5, 5);
        CompletionOdds odds = new CompletionOdds(stackOf(TileType.CastleWall, 4), 2);
        Player player = game.getRound().getPlayer(0);

        // The tube extends the castle of the starting tile to the north. It has 2 tiles and scores 2 now and 4 when complete.
        ZeroSumMove move = findMove(TileType.CastleTube, TileRotation.TILTED_RIGHT, 2, 1, TerrainType.CASTLE, player, odds);

        assertEquals(0.8 * (4 - 2), move.getPotential(), DELTA, "The only open spot is filled with a chance above 85%, so it counts as certain!");
    }

    @Test
    @DisplayName("Without an estimate the potential is zero")
    void testNoPotentialByDefault() {
        game.newRound(2, 5, 5);
        Player player = game.getRound().getPlayer(0);

        ZeroSumMove move = findMove(TileType.CastleTube, TileRotation.TILTED_RIGHT, 2, 1, TerrainType.CASTLE, player, PatternPotential.NONE);

        assertEquals(0, move.getPotential(), DELTA);
    }

    @Test
    @DisplayName("A castle that no remaining tile can complete adds nothing")
    void testCastleThatCannotBeCompleted() {
        game.newRound(2, 5, 5);
        CompletionOdds odds = new CompletionOdds(stackOf(TileType.Monastery, 40), 2);
        Player player = game.getRound().getPlayer(0);

        ZeroSumMove move = findMove(TileType.CastleTube, TileRotation.TILTED_RIGHT, 2, 1, TerrainType.CASTLE, player, odds);

        assertEquals(0, move.getPotential(), DELTA, "No monastery tile closes the castle!");
    }

    private ZeroSumMove findMove(TileType type, TileRotation rotation, int x, int y, TerrainType meepleType, Player player,
            PatternPotential potential) {
        Collection<ZeroSumMove> moves = game.getGrid().getPossibleMoves(new Tile(type), player, settings, potential);
        assertTrue(!moves.isEmpty(), "There should be moves for " + type);
        return moves.stream()
                .filter(it -> it.getX() == x && it.getY() == y && it.getRequiredTileRotation() == rotation && it.getMeepleType() == meepleType)
                .findFirst().orElseThrow(() -> new AssertionError("Move with " + type + " in rotation " + rotation + " on (" + x + "|" + y + ")"));
    }

    private static TileStack stackOf(TileType type, int count) {
        TileDistribution distribution = new TileDistribution();
        for (TileType other : TileType.validTiles()) {
            distribution.setQuantity(other, 0);
        }
        distribution.setQuantity(type, count);
        return new TileStack(distribution, 1, 1L);
    }
}
