package carcassonne.view.menubar;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import carcassonne.model.Goods;
import carcassonne.model.MeepleKind;
import carcassonne.model.Player;
import carcassonne.model.Prisoner;
import carcassonne.model.Round;
import carcassonne.model.tile.Expansion;
import carcassonne.model.tile.TileDistributionPreset;
import carcassonne.settings.GameSettings;
import carcassonne.settings.RuleOption;
import carcassonne.util.Messages;
import carcassonne.view.util.TextScale;

/**
 * The scoreboard table: columns for what the game has, the mark of the active player and the room it needs.
 */
class ScoreboardTest {
    private static final int SCREEN_WIDTH = 1920;
    private double previousScale;

    @BeforeEach
    void rememberScale() {
        previousScale = TextScale.load();
    }

    @AfterEach
    void restoreScale() {
        TextScale.save(previousScale);
    }

    private static Round round(GameSettings settings, int players) {
        settings.setNumberOfPlayers(players);
        return new Round(players, null, null, settings);
    }

    private static List<String> header(Scoreboard scoreboard) {
        return scoreboard.getRows().get(0).stream().map(String::toLowerCase).toList();
    }

    @Test
    @DisplayName("A game of the base game has a table with the player, the points and the meeples only")
    void baseGameTest() {
        GameSettings settings = new GameSettings();
        TileDistributionPreset.OFFICIAL.applyTo(settings.getTileDistribution());
        Round round = round(settings, 3);
        Scoreboard scoreboard = new Scoreboard(settings, null);
        assertEquals(List.of(), scoreboard.getRows(), "No table before a round");
        scoreboard.rebuild(3);
        for (int seat = 0; seat < 3; seat++) {
            scoreboard.update(round.getPlayer(seat));
        }
        List<List<String>> rows = scoreboard.getRows();
        assertEquals(4, rows.size());
        assertEquals(List.of(Messages.get("scoreboard.col.player"), Messages.get("scoreboard.col.points"), Messages.get("scoreboard.col.meeples")),
                header(scoreboard));
        assertEquals("0", rows.get(1).get(1));
        assertEquals("7", rows.get(1).get(2));
        scoreboard.disable();
        assertEquals(List.of(), scoreboard.getRows());
    }

    @Test
    @DisplayName("Each expansion adds its columns, which stay for the game and go with the next round")
    void expansionColumnsTest() {
        for (Expansion expansion : Expansion.values()) {
            GameSettings settings = new GameSettings();
            TileDistributionPreset.OFFICIAL.applyTo(settings.getTileDistribution());
            expansion.addTo(settings.getTileDistribution());
            Round round = round(settings, 2);
            Scoreboard scoreboard = new Scoreboard(settings, null);
            scoreboard.rebuild(2);
            scoreboard.update(round.getPlayer(0));
            List<String> columns = header(scoreboard);
            assertEquals(settings.isTradersAndBuildersEnabled(), columns.contains(Messages.get("goods.wine")), expansion.name());
            assertEquals(settings.isGoldMinesEnabled(), columns.contains(Messages.get("scoreboard.gold")), expansion.name());
            assertEquals(settings.isTowerEnabled(), columns.contains(Messages.get("scoreboard.tower")), expansion.name());
            assertEquals(settings.isTowerEnabled(), columns.contains(Messages.get("scoreboard.col.prisoners")), expansion.name());
            assertEquals(settings.isLargeMeepleEnabled() || settings.isAbbeyAndMayorEnabled() || settings.isTradersAndBuildersEnabled(),
                    columns.contains(Messages.get("scoreboard.col.pieces")), expansion.name());
        }
        GameSettings plain = new GameSettings();
        TileDistributionPreset.OFFICIAL.applyTo(plain.getTileDistribution());
        Scoreboard scoreboard = new Scoreboard(plain, null);
        scoreboard.rebuild(2);
        scoreboard.update(round(plain, 2).getPlayer(0));
        assertFalse(header(scoreboard).contains(Messages.get("scoreboard.col.tokens")));
        plain.setEnabled(RuleOption.KING_AND_ROBBER, true);
        scoreboard.update(round(plain, 2).getPlayer(0));
        assertTrue(header(scoreboard).contains(Messages.get("scoreboard.col.tokens")));
        scoreboard.rebuild(2);
        assertEquals(3, header(scoreboard).size(), "A new round forgets the columns of the last one");
    }

    @Test
    @DisplayName("The row of the active player has the arrow, the others have none")
    void activePlayerTest() {
        GameSettings settings = new GameSettings();
        Round round = round(settings, 2);
        Scoreboard scoreboard = new Scoreboard(settings, null);
        scoreboard.rebuild(2);
        scoreboard.update(round.getPlayer(0));
        scoreboard.update(round.getPlayer(1));
        scoreboard.setActivePlayer(round.getPlayer(1));
        List<List<String>> rows = scoreboard.getRows();
        assertFalse(rows.get(1).get(0).startsWith("\u25B6"));
        assertTrue(rows.get(2).get(0).startsWith("\u25B6"), rows.get(2).get(0));
        assertTrue(rows.get(2).get(0).endsWith(settings.getPlayerName(1)));
    }

    @Test
    @DisplayName("A column does not get narrower when a piece is used up, so the other columns stay where they are")
    void stableWidthTest() {
        GameSettings settings = new GameSettings();
        settings.setEnabled(RuleOption.KING_AND_ROBBER, true);
        Round round = round(settings, 2);
        Scoreboard scoreboard = new Scoreboard(settings, null);
        scoreboard.rebuild(2);
        Player player = round.getPlayer(0);
        player.setKing(true);
        player.setRobber(true);
        scoreboard.update(player);
        int full = scoreboard.getPanel().getPreferredSize().width;
        player.setKing(false);
        player.setRobber(false);
        scoreboard.update(player);
        assertEquals(full, scoreboard.getPanel().getPreferredSize().width);
    }

    @Test
    @DisplayName("A table of five players with every column filled fits a full HD screen at the usual text sizes")
    void widthTest() {
        for (double scale : new double[] {1.0, 1.25, 1.5}) {
            TextScale.save(scale);
            GameSettings settings = new GameSettings();
            TileDistributionPreset.OFFICIAL_ALL.applyTo(settings.getTileDistribution());
            settings.setEnabled(RuleOption.KING_AND_ROBBER, true);
            Round round = round(settings, GameSettings.MAXIMAL_PLAYERS);
            Scoreboard scoreboard = new Scoreboard(settings, null);
            scoreboard.rebuild(GameSettings.MAXIMAL_PLAYERS);
            for (int seat = 0; seat < GameSettings.MAXIMAL_PLAYERS; seat++) {
                Player player = round.getPlayer(seat);
                Player other = round.getPlayer((seat + 1) % GameSettings.MAXIMAL_PLAYERS);
                player.addGoods(Goods.WINE, 3);
                player.addGoods(Goods.GRAIN, 2);
                player.addGoods(Goods.CLOTH, 1);
                player.addGold(12);
                player.setKing(true);
                player.setRobber(true);
                player.addPrisoner(new Prisoner(other, MeepleKind.LARGE));
                player.addPrisoner(new Prisoner(round.getPlayer((seat + 2) % GameSettings.MAXIMAL_PLAYERS), MeepleKind.MAYOR));
                scoreboard.update(player);
            }
            scoreboard.updateStackSize(71);
            List<List<String>> rows = scoreboard.getRows();
            assertEquals(11, rows.get(0).size(), "Every column of the game is there");
            int width = scoreboard.getPanel().getPreferredSize().width;
            assertTrue(width <= SCREEN_WIDTH, "The table needs " + width + " pixels at the text size " + scale);
        }
    }
}
