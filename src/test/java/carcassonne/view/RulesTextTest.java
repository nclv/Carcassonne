package carcassonne.view;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Locale;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import carcassonne.model.tile.Expansion;
import carcassonne.settings.GameSettings;
import carcassonne.settings.RuleOption;
import carcassonne.util.Messages;
import carcassonne.view.util.RulesText;
import carcassonne.view.util.RulesText.Section;

/**
 * The rules window explains only what the game that is set up contains.
 */
class RulesTextTest {

    private static List<String> headings(GameSettings settings) {
        return RulesText.sections(settings).stream().map(Section::heading).toList();
    }

    // the paragraphs of every section, as the texts of the language
    private static String text(GameSettings settings) {
        return String.join("\n", RulesText.sections(settings).stream().flatMap(it -> it.items().stream()).toList());
    }

    @Test
    @DisplayName("A game without expansions explains the base game only")
    void baseGameTest() {
        GameSettings settings = new GameSettings();
        assertEquals(List.of("", Messages.get("rules.heading.turn"), Messages.get("rules.heading.scoring"), Messages.get("rules.heading.end"),
                Messages.get("rules.heading.scoreboard"), Messages.get("rules.heading.view")), headings(settings));
        String page = text(settings);
        assertFalse(page.contains(Messages.get("scoreboard.specialsTip")), "There are no special pieces to explain");
        assertTrue(page.contains(Messages.get("rules.turn.occupied")));
        assertTrue(page.contains(Messages.get("rules.turn.tie")));
    }

    @Test
    @DisplayName("Every expansion adds its own section when its tiles are in the game")
    void expansionTest() {
        for (Expansion expansion : Expansion.values()) {
            GameSettings settings = new GameSettings();
            expansion.addTo(settings.getTileDistribution());
            assertTrue(headings(settings).contains(expansion.getName()), expansion.name());
            assertEquals(headings(new GameSettings()).size() + 1, headings(settings).size(), expansion.name());
            expansion.removeFrom(settings.getTileDistribution());
            assertFalse(headings(settings).contains(expansion.getName()), expansion.name() + " removed");
        }
    }

    @Test
    @DisplayName("The section of The Gold Mines explains the ingots, taking them and the scoring, in both languages")
    void goldMinesTest() {
        GameSettings settings = new GameSettings();
        assertFalse(text(settings).contains(Messages.get("rules.gold.place")));
        Expansion.GOLD_MINES.addTo(settings.getTileDistribution());
        for (Locale locale : List.of(Locale.ROOT, Locale.FRENCH)) {
            Messages.use(locale);
            String page = text(settings);
            assertTrue(page.contains(Messages.get("rules.gold.place")), locale.toString());
            assertTrue(page.contains(Messages.get("rules.gold.collect")), locale.toString());
            assertTrue(page.contains(Messages.get("rules.gold.end")), locale.toString());
            assertTrue(page.contains(Messages.get("scoreboard.specialsTip")), "The scoreboard shows the gold, locale " + locale);
        }
    }

    @Test
    @DisplayName("The options change the text of the rules they change")
    void optionTest() {
        GameSettings settings = new GameSettings();
        settings.setAllowFortifying(true);
        settings.setSplitPatternScore(true);
        String page = text(settings);
        assertTrue(page.contains(Messages.get("rules.turn.fortifying")));
        assertTrue(page.contains(Messages.get("rules.turn.split")));
        assertFalse(page.contains(Messages.get("rules.turn.occupied")));

        settings.setKingAndRobber(true);
        assertTrue(headings(settings).contains(Messages.get("rules.heading.king")));
        assertTrue(text(settings).contains(Messages.get("scoreboard.specialsTip")));

        Expansion.INNS_AND_CATHEDRALS.addTo(settings.getTileDistribution());
        assertTrue(text(settings).contains(Messages.get("rules.inns.road")));
        settings.setEnabled(RuleOption.LEGACY_INNS_AND_CATHEDRALS, true);
        assertTrue(text(settings).contains(Messages.get("rules.inns.roadLegacy")));
        assertFalse(text(settings).contains(Messages.get("rules.inns.cathedral")));
    }

    @Test
    @DisplayName("The names of the expansions are escaped in the page")
    void escapeTest() {
        GameSettings settings = new GameSettings();
        Expansion.ABBEY_AND_MAYOR.addTo(settings.getTileDistribution());
        assertTrue(RulesText.html(settings).contains("Abbey &amp; Mayor"));
    }

    @Test
    @DisplayName("A short label before the first colon is bold, a sentence with a colon is not")
    void labelTest() {
        GameSettings settings = new GameSettings();
        String page = RulesText.html(settings);
        assertTrue(page.contains("<li><b>Road</b>: 1 point per tile, complete or not.</li>"));
        assertFalse(page.contains("<b>The menu bar"), "The scoreboard text is a sentence");
        Messages.use(Locale.FRENCH);
        assertTrue(RulesText.html(settings).contains("<li><b>Route</b> : 1 point par tuile"));
    }

    @AfterEach
    void restoreEnglish() {
        Messages.use(Locale.ROOT);
    }
}
