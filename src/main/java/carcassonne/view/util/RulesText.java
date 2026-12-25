package carcassonne.view.util;

import java.util.ArrayList;
import java.util.List;

import carcassonne.model.tile.Expansion;
import carcassonne.settings.GameSettings;
import carcassonne.settings.RuleOption;
import carcassonne.util.Messages;

/**
 * The rules of the game as a player needs them: the turn, the scoring and the controls, and one section for every
 * expansion and option that the current settings switch on. A section of a feature that is not in the game would only
 * confuse.
 */
public final class RulesText {
    private static final int MAXIMAL_LABEL_LENGTH = 30;

    /**
     * A part of the rules.
     * @param heading is the title of the section, empty for the introduction.
     * @param items are the paragraphs of the section.
     */
    public record Section(String heading, List<String> items) {
    }

    private RulesText() {
        // private constructor ensures non-instantiability!
    }

    /**
     * Collects the rules that apply to a game.
     * @param settings are the settings of the game.
     * @return the sections in reading order.
     */
    public static List<Section> sections(GameSettings settings) {
        List<Section> sections = new ArrayList<>();
        sections.add(new Section("", List.of(Messages.get("rules.intro"))));
        sections.add(turn(settings));
        sections.add(scoring());
        sections.add(new Section(Messages.get("rules.heading.end"), List.of(Messages.get("rules.end"))));
        if (settings.isLargeMeepleEnabled()) {
            sections.add(innsAndCathedrals(settings));
        }
        if (Expansion.RIVER.isIncludedIn(settings.getTileDistribution()::getQuantity)) {
            sections.add(new Section(Expansion.RIVER.getName(), List.of(Messages.get("rules.river"))));
        }
        if (settings.isAbbeyAndMayorEnabled()) {
            sections.add(new Section(Expansion.ABBEY_AND_MAYOR.getName(),
                    keys("rules.abbey.abbey", "rules.abbey.mayor", "rules.abbey.wagon", "rules.abbey.barn")));
        }
        if (settings.isTradersAndBuildersEnabled()) {
            sections.add(
                    new Section(Expansion.TRADERS_AND_BUILDERS.getName(), keys("rules.traders.goods", "rules.traders.builder", "rules.traders.pig")));
        }
        if (settings.isGoldMinesEnabled()) {
            sections.add(new Section(Expansion.GOLD_MINES.getName(), keys("rules.gold.place", "rules.gold.collect", "rules.gold.end")));
        }
        if (settings.isTowerEnabled()) {
            sections.add(new Section(Expansion.TOWER.getName(),
                    keys("rules.tower.build", "rules.tower.capture", "rules.tower.meeple", "rules.tower.ransom")));
        }
        if (settings.isKingAndRobber()) {
            sections.add(new Section(Messages.get("rules.heading.king"), keys("rules.king")));
        }
        sections.add(scoreboard(settings));
        sections.add(new Section(Messages.get("rules.heading.view"), keys("rules.view")));
        return sections;
    }

    /**
     * Writes the rules of a game as a page of HTML.
     * @param settings are the settings of the game.
     * @return the HTML text.
     */
    public static String html(GameSettings settings) {
        StringBuilder html = new StringBuilder("<html><body>");
        for (Section section : sections(settings)) {
            if (section.heading().isEmpty()) {
                section.items().forEach(it -> html.append("<p>").append(escape(it)).append("</p>"));
            } else {
                html.append("<h3>").append(escape(section.heading())).append("</h3><ul>");
                section.items().forEach(it -> html.append("<li>").append(withBoldLabel(it)).append("</li>"));
                html.append("</ul>");
            }
        }
        return html.append("</body></html>").toString();
    }

    // an item like "Road: 1 point per tile" starts with a short label that the reader scans for
    private static String withBoldLabel(String item) {
        int colon = item.indexOf(':');
        String label = colon > 0 ? item.substring(0, colon).stripTrailing() : "";
        if (label.isEmpty() || label.length() > MAXIMAL_LABEL_LENGTH || label.indexOf('.') >= 0) {
            return escape(item);
        }
        return "<b>" + escape(label) + "</b>" + escape(item.substring(label.length()));
    }

    private static Section turn(GameSettings settings) {
        List<String> items = keys("rules.turn.tile", "rules.turn.meeple");
        items.add(Messages.get(settings.isAllowingFortifying() ? "rules.turn.fortifying" : "rules.turn.occupied"));
        items.add(Messages.get("rules.turn.score") + " " + Messages.get(settings.getSplitPatternScore() ? "rules.turn.split" : "rules.turn.tie"));
        boolean discarding = settings.getTilesPerPlayer() == 1 && !settings.isEnabled(RuleOption.LEGACY_TILE_DROPPING);
        items.add(Messages.get(discarding ? "rules.turn.skip" : "rules.turn.skipHand"));
        return new Section(Messages.get("rules.heading.turn"), items);
    }

    private static Section scoring() {
        return new Section(Messages.get("rules.heading.scoring"),
                keys("rules.score.road", "rules.score.castle", "rules.score.monastery", "rules.score.fields"));
    }

    private static Section innsAndCathedrals(GameSettings settings) {
        boolean legacy = settings.isEnabled(RuleOption.LEGACY_INNS_AND_CATHEDRALS);
        List<String> items = keys(legacy ? "rules.inns.roadLegacy" : "rules.inns.road",
                legacy ? "rules.inns.cathedralLegacy" : "rules.inns.cathedral", "rules.inns.large");
        return new Section(Expansion.INNS_AND_CATHEDRALS.getName(), items);
    }

    private static Section scoreboard(GameSettings settings) {
        String text = Messages.get("rules.scoreboard");
        if (settings.isLargeMeepleEnabled() || settings.isAbbeyAndMayorEnabled() || settings.isTradersAndBuildersEnabled()
                || settings.isGoldMinesEnabled() || settings.isTowerEnabled() || settings.isKingAndRobber()) {
            text += " " + Messages.get("scoreboard.specialsTip");
        }
        return new Section(Messages.get("rules.heading.scoreboard"), List.of(text));
    }

    private static List<String> keys(String... keys) {
        List<String> texts = new ArrayList<>();
        for (String key : keys) {
            texts.add(Messages.get(key));
        }
        return texts;
    }

    private static String escape(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
