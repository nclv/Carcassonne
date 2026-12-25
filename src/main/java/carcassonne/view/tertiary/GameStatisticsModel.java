package carcassonne.view.tertiary;

import java.util.stream.IntStream;

import javax.swing.table.AbstractTableModel;

import carcassonne.model.Round;
import carcassonne.model.terrain.TerrainType;
import carcassonne.util.Messages;

/**
 * Model class for the game statistics view. Acts as an adapter that offers the data of the round to the game statistics
 * view.
 * @author Timur Saglam
 */
public class GameStatisticsModel extends AbstractTableModel {

    private static final long serialVersionUID = -7138458001360243937L; // generated UID
    private final Round round;
    private final boolean bonus;
    private static final String[] HEADER = {Messages.get("statistics.player"), Messages.get("statistics.castle"), Messages.get("statistics.road"),
            Messages.get("statistics.monastery"), Messages.get("statistics.field")};

    /**
     * Creates the game statistics model with the current round. The bonus column is there if any player scored points that
     * belong to no feature: goods, gold or ransom.
     * @param round is the current round.
     */
    public GameStatisticsModel(Round round) {
        this.round = round;
        bonus = IntStream.range(0, round.getPlayerCount()).anyMatch(it -> round.getPlayer(it).getTerrainScore(TerrainType.OTHER) != 0);
    }

    @Override
    public int getColumnCount() {
        return HEADER.length + (bonus ? 2 : 1);
    }

    @Override
    public String getColumnName(int column) {
        if (column < HEADER.length) {
            return HEADER[column];
        }
        return column == getColumnCount() - 1 ? Messages.get("statistics.score") : Messages.get("statistics.bonus");
    }

    @Override
    public int getRowCount() {
        return round.getPlayerCount();
    }

    @Override
    public Object getValueAt(int rowIndex, int columnIndex) {
        if (columnIndex == 0) {
            return round.getPlayer(rowIndex).getName();
        }
        if (columnIndex == getColumnCount() - 1) {
            return round.getPlayer(rowIndex).getScore();
        }
        if (columnIndex == HEADER.length) {
            return round.getPlayer(rowIndex).getTerrainScore(TerrainType.OTHER);
        }
        return round.getPlayer(rowIndex).getTerrainScore(TerrainType.values()[columnIndex - 1]);
    }
}
