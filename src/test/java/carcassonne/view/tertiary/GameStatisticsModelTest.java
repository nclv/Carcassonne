package carcassonne.view.tertiary;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import carcassonne.model.Round;
import carcassonne.model.terrain.TerrainType;
import carcassonne.model.tile.Expansion;
import carcassonne.settings.GameSettings;
import carcassonne.util.Messages;

/**
 * The table of the game statistics: a bonus column only in games where a player scored points that no feature gives.
 */
class GameStatisticsModelTest {

    private static Round round() {
        GameSettings settings = new GameSettings();
        Expansion.GOLD_MINES.addTo(settings.getTileDistribution());
        return new Round(2, null, null, settings);
    }

    @Test
    @DisplayName("A game without goods, gold and ransom has the columns of the features and the score")
    void plainTest() {
        Round round = round();
        round.getPlayer(0).addPoints(5, TerrainType.ROAD);
        GameStatisticsModel model = new GameStatisticsModel(round);
        assertEquals(6, model.getColumnCount());
        assertEquals(Messages.get("statistics.score"), model.getColumnName(5));
        assertEquals(5, model.getValueAt(0, 2));
        assertEquals(5, model.getValueAt(0, 5));
    }

    @Test
    @DisplayName("Goods, gold and ransom have a bonus column before the score, which also takes a negative bonus")
    void bonusTest() {
        Round round = round();
        round.getPlayer(0).addPoints(12, TerrainType.CASTLE);
        round.getPlayer(0).addPoints(10, TerrainType.OTHER);
        round.getPlayer(1).addPoints(4, TerrainType.FIELDS);
        round.getPlayer(1).addPoints(-3, TerrainType.OTHER);
        GameStatisticsModel model = new GameStatisticsModel(round);
        assertEquals(7, model.getColumnCount());
        assertEquals(Messages.get("statistics.bonus"), model.getColumnName(5));
        assertEquals(Messages.get("statistics.score"), model.getColumnName(6));
        assertEquals(10, model.getValueAt(0, 5));
        assertEquals(-3, model.getValueAt(1, 5));
        assertEquals(12, model.getValueAt(0, 1), "The castle column has the castles only");
        assertEquals(22, model.getValueAt(0, 6));
        assertEquals(1, model.getValueAt(1, 6));
    }
}
