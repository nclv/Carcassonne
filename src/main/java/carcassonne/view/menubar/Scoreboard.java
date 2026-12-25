package carcassonne.view.menubar;

import java.awt.Font;
import java.awt.event.ActionListener;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.StringJoiner;

import javax.swing.JLabel;

import carcassonne.model.Goods;
import carcassonne.model.MeepleKind;
import carcassonne.model.Player;
import carcassonne.settings.GameSettings;
import carcassonne.util.Messages;
import carcassonne.view.NotifiableView;
import carcassonne.view.main.MainView;
import carcassonne.view.util.SwingColors;
import carcassonne.view.util.TextScale;

/**
 * Is the scoreboard class of the game. Manages a score label for each player.
 * @author Timur Saglam
 */
public class Scoreboard implements NotifiableView {
    private static final String FONT_TYPE = "Helvetica";
    private static final int FONT_SIZE = 12;
    private static final String TOOL_TIP_KEY = "scoreboard.tip";
    private static final String PLAYER_SPACE = "    ";
    private static final String LARGE_LETTER = Messages.get("scoreboard.largeLetter");
    private static final String MAYOR_LETTER = Messages.get("meeple.mayorLetter");
    private static final String BARN_LETTER = Messages.get("meeple.barnLetter");
    private static final String WAGON_LETTER = Messages.get("meeple.wagonLetter");
    private static final String BUILDER_LETTER = Messages.get("meeple.builderLetter");
    private static final String PIG_LETTER = Messages.get("meeple.pigLetter");
    private static final String ABBEY_LETTER = Messages.get("scoreboard.abbeyLetter");
    private static final String KING_LETTER = Messages.get("scoreboard.kingLetter");
    private static final String ROBBER_LETTER = Messages.get("scoreboard.robberLetter");
    private static final String STACK_SPACE = "   ";
    private final JLabel[] scoreLabels;
    private final int[] scores;
    private final int[] freeMeeples;
    private final String[] specials;
    private final JLabel stackSizeLabel;
    private final List<JLabel> allLabels;
    private final List<ActionListener> settingsListeners;
    private final GameSettings settings;

    /**
     * Standard constructor. Creates score board.
     * @param settings are the {@link GameSettings}.
     * @param mainView is the main user interface.
     */
    public Scoreboard(GameSettings settings, MainView mainView) { // TODO (MEDIUM) [UI] link with players?
        this.settings = settings;
        scoreLabels = new JLabel[GameSettings.MAXIMAL_PLAYERS];
        scores = new int[GameSettings.MAXIMAL_PLAYERS];
        freeMeeples = new int[GameSettings.MAXIMAL_PLAYERS];
        specials = new String[GameSettings.MAXIMAL_PLAYERS];
        Arrays.fill(specials, "");
        settingsListeners = new ArrayList<>();
        for (int i = 0; i < scoreLabels.length; i++) {
            scoreLabels[i] = new JLabel();
            scoreLabels[i].setForeground(SwingColors.of(settings.getPlayerColor(i)));
            MenuViewListener listener = new MenuViewListener(i, settings, mainView);
            settingsListeners.add(listener);
            scoreLabels[i].addMouseListener(listener);
        }
        stackSizeLabel = new JLabel();
        allLabels = new ArrayList<>(Arrays.asList(scoreLabels));
        allLabels.add(stackSizeLabel);
        for (JLabel label : allLabels) {
            label.setFont(new Font(FONT_TYPE, Font.BOLD, TextScale.scaled(FONT_SIZE)));
        }
    }

    /**
     * Disables all the scoreboard labels.
     */
    public void disable() {
        allLabels.forEach(it -> it.setVisible(false));
        stackSizeLabel.setVisible(false);
    }

    /**
     * Grants access to the labels themselves.
     * @return the list of labels.
     */
    public List<JLabel> getLabels() {
        return allLabels;
    }

    /**
     * Only shows the specified amount of labels.
     * @param playerCount is the amount of players to show labels for.
     */
    public void rebuild(int playerCount) {
        for (int i = 0; i < playerCount; i++) {
            scoreLabels[i].setVisible(true);
        }
        stackSizeLabel.setVisible(true);
    }

    /**
     * Updates a specific player label of the scoreboard.
     * @param player is the player whose scoreboard should be updated.
     */
    public void update(Player player) {
        int number = player.getNumber();
        scores[number] = player.getScore();
        freeMeeples[number] = player.getFreeMeeples();
        specials[number] = describeSpecials(player);
        scoreLabels[number].setText(describe(number, player.getName()));
        scoreLabels[number].setToolTipText(tipFor(number, player.getName()));
    }

    /**
     * Updates the stack size label.
     * @param stackSize is the updated size of the stack.
     */
    public void updateStackSize(int stackSize) {
        stackSizeLabel.setText(STACK_SPACE + Messages.format("scoreboard.stack", stackSize));
    }

    /**
     * Grants access to a specific mouse listener of one of the players settings.
     * @param playerNumber specifies the player.
     * @return the correlating mouse listener.
     */
    public ActionListener getSettingsListener(int playerNumber) {
        return settingsListeners.get(playerNumber);
    }

    @Override
    public void notifyChange() {
        for (int i = 0; i < scoreLabels.length; i++) {
            scoreLabels[i].setForeground(SwingColors.of(settings.getPlayerColor(i)));
            if (!scoreLabels[i].getText().isEmpty()) { // replace only the player name:
                scoreLabels[i].setText(describe(i, settings.getPlayerName(i)));
            }
            scoreLabels[i].setToolTipText(tipFor(i, settings.getPlayerName(i)));
        }
    }

    private static String describeSpecials(Player player) {
        StringBuilder text = new StringBuilder();
        append(text, player.hasSpecialMeeple(MeepleKind.LARGE), LARGE_LETTER);
        append(text, player.hasSpecialMeeple(MeepleKind.MAYOR), MAYOR_LETTER);
        append(text, player.hasSpecialMeeple(MeepleKind.BARN), BARN_LETTER);
        append(text, player.hasSpecialMeeple(MeepleKind.WAGON), WAGON_LETTER);
        append(text, player.hasSpecialMeeple(MeepleKind.BUILDER), BUILDER_LETTER);
        append(text, player.hasSpecialMeeple(MeepleKind.PIG), PIG_LETTER);
        append(text, player.hasAbbey(), ABBEY_LETTER);
        append(text, player.hasKing(), KING_LETTER);
        append(text, player.hasRobber(), ROBBER_LETTER);
        StringJoiner goods = new StringJoiner(", ", " (", ")");
        goods.setEmptyValue("");
        for (Goods kind : Goods.values()) {
            if (player.getGoodsCount(kind) > 0) {
                goods.add(Messages.get("goods." + kind.name().toLowerCase(Locale.ROOT)) + " " + player.getGoodsCount(kind));
            }
        }
        if (player.getGold() > 0) {
            goods.add(Messages.get("scoreboard.gold") + " " + player.getGold());
        }
        return text + goods.toString();
    }

    private static void append(StringBuilder text, boolean has, String letter) {
        if (has) {
            text.append(text.isEmpty() ? " + " : " ").append(letter);
        }
    }

    private String tipFor(int number, String playerName) {
        String tip = Messages.format(TOOL_TIP_KEY, playerName);
        return specials[number].isEmpty() ? tip : tip + " " + Messages.get("scoreboard.specialsTip");
    }

    private String describe(int number, String playerName) {
        return Messages.format("scoreboard.player", playerName, scores[number], freeMeeples[number], specials[number]) + PLAYER_SPACE;
    }
}
