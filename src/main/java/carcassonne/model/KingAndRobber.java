package carcassonne.model;

import java.util.Collection;
import java.util.Optional;

import carcassonne.model.grid.GridPattern;
import carcassonne.model.terrain.TerrainType;

/**
 * The King and Robber tokens of the expansion. The player who completes a castle bigger than every castle completed
 * before gets the king, and the same goes for roads and the robber. At the end of the game the king gives one point for
 * every completed castle and the robber one point for every completed road.
 * @author Timur Saglam
 */
public class KingAndRobber {
    private Player king;
    private Player robber;
    private int kingSize;
    private int robberSize;

    /**
     * Passes the tokens on after a turn.
     * @param completed are the patterns that were completed in the turn.
     * @param completer is the player whose turn it was.
     */
    public void patternsCompleted(Collection<? extends GridPattern> completed, Player completer) {
        int biggestCastle = kingSize;
        int biggestRoad = robberSize;
        for (GridPattern pattern : completed) {
            if (pattern.getType() == TerrainType.CASTLE && pattern.getSize() > biggestCastle) {
                biggestCastle = pattern.getSize();
                passKing(completer);
            } else if (pattern.getType() == TerrainType.ROAD && pattern.getSize() > biggestRoad) {
                biggestRoad = pattern.getSize();
                passRobber(completer);
            }
        }
        kingSize = biggestCastle;
        robberSize = biggestRoad;
    }

    private void passKing(Player holder) {
        if (king != null) {
            king.setKing(false);
        }
        king = holder;
        holder.setKing(true);
    }

    private void passRobber(Player holder) {
        if (robber != null) {
            robber.setRobber(false);
        }
        robber = holder;
        holder.setRobber(true);
    }

    /**
     * Gives the end of game points to the holders of the tokens.
     * @param patterns are all patterns of the grid.
     */
    public void scoreEnd(Collection<? extends GridPattern> patterns) {
        long castles = patterns.stream().filter(it -> it.getType() == TerrainType.CASTLE && it.isComplete()).count();
        long roads = patterns.stream().filter(it -> it.getType() == TerrainType.ROAD && it.isComplete()).count();
        if (king != null) {
            king.addPoints((int) castles, TerrainType.CASTLE);
        }
        if (robber != null) {
            robber.addPoints((int) roads, TerrainType.ROAD);
        }
    }

    /**
     * Returns the holder of the king.
     * @return the player, or empty if no castle was completed yet.
     */
    public Optional<Player> getKing() {
        return Optional.ofNullable(king);
    }

    /**
     * Returns the holder of the robber.
     * @return the player, or empty if no road was completed yet.
     */
    public Optional<Player> getRobber() {
        return Optional.ofNullable(robber);
    }
}
