package carcassonne.view.menubar;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.event.ActionListener;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.StringJoiner;
import java.util.function.Consumer;

import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.ScrollPaneConstants;
import javax.swing.SwingConstants;
import javax.swing.UIManager;

import carcassonne.model.Goods;
import carcassonne.model.MeepleKind;
import carcassonne.model.Player;
import carcassonne.model.Prisoner;
import carcassonne.model.Tower;
import carcassonne.settings.GameSettings;
import carcassonne.util.Messages;
import carcassonne.view.NotifiableView;
import carcassonne.view.main.MainView;
import carcassonne.view.util.SwingColors;
import carcassonne.view.util.TextScale;

/**
 * Is the scoreboard of the game: a table with a row for each player below the menu bar. Every game shows the points and
 * the free meeples, and the columns of what the expansions add appear when the game has them: the special pieces, the
 * goods, the gold, the floors of the towers and the prisoners, and the king and the robber.
 * @author Timur Saglam
 */
public class Scoreboard implements NotifiableView {
    private static final String FONT_TYPE = "Helvetica";
    private static final int FONT_SIZE = 12;
    private static final float HEADER_SCALE = 0.9f;
    private static final String TOOL_TIP_KEY = "scoreboard.tip";
    private static final String ACTIVE_MARK = "\u25B6 ";
    private static final String INACTIVE_MARK = "   ";
    private static final int GAP = 8;
    private static final int PADDING = 4;
    private static final String LARGE_LETTER = Messages.get("scoreboard.largeLetter");
    private static final String MAYOR_LETTER = Messages.get("meeple.mayorLetter");
    private static final String BARN_LETTER = Messages.get("meeple.barnLetter");
    private static final String WAGON_LETTER = Messages.get("meeple.wagonLetter");
    private static final String BUILDER_LETTER = Messages.get("meeple.builderLetter");
    private static final String PIG_LETTER = Messages.get("meeple.pigLetter");
    private static final String ABBEY_LETTER = Messages.get("scoreboard.abbeyLetter");
    private static final String KING_LETTER = Messages.get("scoreboard.kingLetter");
    private static final String ROBBER_LETTER = Messages.get("scoreboard.robberLetter");

    // the columns of the table with the key of the header text; the first four are in every game when they have a value
    private enum Column {
        PLAYER("scoreboard.col.player"),
        POINTS("scoreboard.col.points"),
        MEEPLES("scoreboard.col.meeples"),
        PIECES("scoreboard.col.pieces"),
        WINE("goods.wine"),
        GRAIN("goods.grain"),
        CLOTH("goods.cloth"),
        GOLD("scoreboard.gold"),
        FLOORS("scoreboard.tower"),
        PRISONERS("scoreboard.col.prisoners"),
        TOKENS("scoreboard.col.tokens");

        private final String key;

        Column(String key) {
            this.key = key;
        }
    }

    private static final int COLUMNS = Column.values().length;
    private final JPanel panel;
    private final JScrollPane container;
    private final int[] reservedWidths = new int[COLUMNS];
    private final JLabel[] headers = new JLabel[COLUMNS];
    private final JLabel[][] cells = new JLabel[GameSettings.MAXIMAL_PLAYERS][COLUMNS];
    private final JLabel stackSizeLabel;
    private final boolean[] shown = new boolean[COLUMNS];
    private final String[] names = new String[GameSettings.MAXIMAL_PLAYERS];
    private final Player[] players = new Player[GameSettings.MAXIMAL_PLAYERS];
    private final List<ActionListener> settingsListeners = new ArrayList<>();
    private final GameSettings settings;
    private Consumer<Boolean> towerListener = _ -> {
    };
    private int playerCount;
    private int activeNumber = -1;

    /**
     * Standard constructor. Creates score board.
     * @param settings are the {@link GameSettings}.
     * @param mainView is the main user interface.
     */
    public Scoreboard(GameSettings settings, MainView mainView) {
        this.settings = settings;
        panel = new JPanel(new GridBagLayout());
        Color line = UIManager.getColor("Separator.foreground") != null ? UIManager.getColor("Separator.foreground") : Color.GRAY;
        panel.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, line),
                BorderFactory.createEmptyBorder(PADDING, PADDING, PADDING, PADDING)));
        Font bold = new Font(FONT_TYPE, Font.BOLD, TextScale.scaled(FONT_SIZE));
        Font plain = new Font(FONT_TYPE, Font.PLAIN, TextScale.scaled(FONT_SIZE));
        for (Column column : Column.values()) {
            int alignment = column == Column.PLAYER ? SwingConstants.LEADING : SwingConstants.CENTER;
            JLabel header = new JLabel(capitalized(Messages.get(column.key)), alignment);
            header.setFont(bold.deriveFont(bold.getSize2D() * HEADER_SCALE));
            header.setForeground(UIManager.getColor("Label.disabledForeground"));
            headers[column.ordinal()] = header;
            add(header, 0, column.ordinal());
        }
        for (int row = 0; row < GameSettings.MAXIMAL_PLAYERS; row++) {
            MenuViewListener listener = new MenuViewListener(row, settings, mainView);
            settingsListeners.add(listener);
            for (Column column : Column.values()) {
                JLabel cell = new JLabel("", column == Column.PLAYER ? SwingConstants.LEADING : SwingConstants.CENTER);
                cell.setFont(column == Column.PLAYER ? bold : plain);
                cells[row][column.ordinal()] = cell;
                add(cell, row + 1, column.ordinal());
            }
            cells[row][Column.PLAYER.ordinal()].addMouseListener(listener);
        }
        headers[Column.PIECES.ordinal()].setToolTipText(Messages.get("scoreboard.specialsTip"));
        stackSizeLabel = new JLabel();
        stackSizeLabel.setFont(bold);
        GridBagConstraints constraints = new GridBagConstraints();
        constraints.gridx = COLUMNS;
        constraints.gridy = 0;
        constraints.weightx = 1;
        constraints.anchor = GridBagConstraints.EAST;
        constraints.insets = new Insets(0, GAP, 0, 0);
        panel.add(stackSizeLabel, constraints);
        container = new JScrollPane(panel, ScrollPaneConstants.VERTICAL_SCROLLBAR_NEVER, ScrollPaneConstants.HORIZONTAL_SCROLLBAR_AS_NEEDED);
        container.setBorder(null);
        setVisible(false);
        notifyChange();
    }

    private void setVisible(boolean visible) {
        panel.setVisible(visible);
        container.setVisible(visible);
    }

    private void add(JLabel label, int row, int column) {
        GridBagConstraints constraints = new GridBagConstraints();
        constraints.gridx = column;
        constraints.gridy = row;
        constraints.fill = GridBagConstraints.HORIZONTAL;
        constraints.insets = new Insets(1, GAP, 1, GAP);
        label.setVisible(false);
        panel.add(label, constraints);
    }

    /**
     * Grants access to the panel with the table.
     * @return the panel.
     */
    public JPanel getPanel() {
        return panel;
    }

    /**
     * Grants access to what the main view shows below the menu bar: the panel, which scrolls if the window is narrower.
     * @return the component.
     */
    public JScrollPane getComponent() {
        return container;
    }

    /**
     * Hides the scoreboard.
     */
    public void disable() {
        setVisible(false);
    }

    /**
     * Lists what the table shows: the header row, then a row for each player, with the texts of the visible columns.
     * @return the rows, which are empty while no round is going on.
     */
    public List<List<String>> getRows() {
        List<List<String>> rows = new ArrayList<>();
        if (!panel.isVisible()) {
            return rows;
        }
        rows.add(visibleTexts(headers));
        for (int row = 0; row < playerCount; row++) {
            rows.add(visibleTexts(cells[row]));
        }
        return rows;
    }

    private List<String> visibleTexts(JLabel[] labels) {
        List<String> texts = new ArrayList<>();
        for (int column = 0; column < COLUMNS; column++) {
            if (isShown(column)) {
                texts.add(labels[column].getText().strip());
            }
        }
        return texts;
    }

    private boolean isShown(int column) {
        return column <= Column.MEEPLES.ordinal() || shown[column];
    }

    /**
     * Shows the table for the specified number of players and forgets what the previous game had.
     * @param playerCount is the amount of players to show rows for.
     */
    public void rebuild(int playerCount) {
        this.playerCount = playerCount;
        Arrays.fill(players, null);
        Arrays.fill(shown, false);
        Arrays.fill(reservedWidths, 0);
        activeNumber = -1;
        for (JLabel[] row : cells) {
            for (JLabel cell : row) {
                cell.setText("");
            }
        }
        towerListener.accept(false);
        notifyChange();
        for (int row = 0; row < playerCount; row++) {
            showName(row);
        }
        applyVisibility();
        setVisible(true);
    }

    /**
     * Updates the row of a player.
     * @param player is the player whose row should be updated.
     */
    public void update(Player player) {
        int number = player.getNumber();
        players[number] = player;
        names[number] = player.getName();
        if (player.isTowerGame()) {
            towerListener.accept(true);
        }
        JLabel[] row = cells[number];
        String pieces = describePieces(player);
        String tokens = describeTokens(player);
        showName(number);
        row[Column.POINTS.ordinal()].setText(String.valueOf(player.getScore()));
        row[Column.MEEPLES.ordinal()].setText(String.valueOf(player.getFreeMeeples()));
        row[Column.PIECES.ordinal()].setText(pieces);
        row[Column.WINE.ordinal()].setText(String.valueOf(player.getGoodsCount(Goods.WINE)));
        row[Column.GRAIN.ordinal()].setText(String.valueOf(player.getGoodsCount(Goods.GRAIN)));
        row[Column.CLOTH.ordinal()].setText(String.valueOf(player.getGoodsCount(Goods.CLOTH)));
        row[Column.GOLD.ordinal()].setText(String.valueOf(player.getGold()));
        row[Column.FLOORS.ordinal()].setText(String.valueOf(player.getTowerFloors()));
        row[Column.PRISONERS.ordinal()].setText(describePrisoners(player));
        row[Column.TOKENS.ordinal()].setText(tokens);
        boolean traders = settings.isTradersAndBuildersEnabled() || Arrays.stream(Goods.values()).anyMatch(it -> player.getGoodsCount(it) > 0);
        shown[Column.PIECES.ordinal()] |= !pieces.isEmpty();
        shown[Column.WINE.ordinal()] |= traders;
        shown[Column.GRAIN.ordinal()] |= traders;
        shown[Column.CLOTH.ordinal()] |= traders;
        shown[Column.GOLD.ordinal()] |= settings.isGoldMinesEnabled() || player.getGold() > 0;
        shown[Column.FLOORS.ordinal()] |= player.isTowerGame();
        shown[Column.PRISONERS.ordinal()] |= player.isTowerGame();
        shown[Column.TOKENS.ordinal()] |= settings.isKingAndRobber() || !tokens.isEmpty();
        applyVisibility();
    }

    /**
     * Marks the player whose turn it is.
     * @param player is the active player.
     */
    public void setActivePlayer(Player player) {
        activeNumber = player.getNumber();
        for (int row = 0; row < playerCount; row++) {
            showName(row);
        }
    }

    // the name of a row, with the mark of the active player
    private void showName(int row) {
        cells[row][Column.PLAYER.ordinal()].setText((row == activeNumber ? ACTIVE_MARK : INACTIVE_MARK) + names[row]);
    }

    // the cells of the rows of the players, and the columns that the game has
    private void applyVisibility() {
        for (int column = 0; column < COLUMNS; column++) {
            headers[column].setVisible(isShown(column));
            for (int row = 0; row < GameSettings.MAXIMAL_PLAYERS; row++) {
                cells[row][column].setVisible(isShown(column) && row < playerCount);
            }
        }
        reserveWidths();
        panel.revalidate();
        panel.repaint();
    }

    // a column never gets narrower during a round, so the other columns do not move when a piece is used up
    private void reserveWidths() {
        for (int column = 0; column < COLUMNS; column++) {
            List<JLabel> labels = new ArrayList<>();
            labels.add(headers[column]);
            for (int row = 0; row < GameSettings.MAXIMAL_PLAYERS; row++) {
                labels.add(cells[row][column]);
            }
            int width = reservedWidths[column];
            for (int index = 0; index < labels.size(); index++) {
                labels.get(index).setPreferredSize(null);
                if (index == 0 || index <= playerCount) {
                    width = Math.max(width, labels.get(index).getPreferredSize().width);
                }
            }
            reservedWidths[column] = width;
            for (JLabel label : labels) {
                label.setPreferredSize(new Dimension(width, label.getPreferredSize().height));
            }
        }
    }

    /**
     * Updates the stack size label.
     * @param stackSize is the updated size of the stack.
     */
    public void updateStackSize(int stackSize) {
        stackSizeLabel.setText(Messages.format("scoreboard.stack", stackSize));
    }

    /**
     * Sets what happens when the scoreboard learns that the game has towers, or that the game is a new one.
     * @param listener receives true if the game has towers.
     */
    public void setTowerListener(Consumer<Boolean> listener) {
        towerListener = listener;
    }

    /**
     * Lists the meeples of a player that other players hold as prisoners, which the player can buy back.
     * @param payer is the player who owns the meeples.
     * @return one entry for each jailer and kind of meeple.
     */
    public List<Tower.Ransom> ransomsOf(Player payer) {
        List<Tower.Ransom> found = new ArrayList<>();
        for (Player jailer : players) {
            if (jailer == null || jailer == payer) {
                continue;
            }
            for (Prisoner prisoner : jailer.getPrisoners()) {
                Tower.Ransom ransom = new Tower.Ransom(jailer, prisoner.kind());
                if (prisoner.owner() == payer && !found.contains(ransom)) {
                    found.add(ransom);
                }
            }
        }
        return found;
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
        for (int row = 0; row < GameSettings.MAXIMAL_PLAYERS; row++) {
            JLabel name = cells[row][Column.PLAYER.ordinal()];
            names[row] = settings.getPlayerName(row);
            name.setForeground(SwingColors.of(settings.getPlayerColor(row)));
            name.setToolTipText(Messages.format(TOOL_TIP_KEY, names[row]));
            if (!name.getText().isEmpty()) {
                showName(row);
            }
        }
        if (playerCount > 0) {
            applyVisibility();
        }
    }

    private static String describePieces(Player player) {
        StringJoiner text = new StringJoiner(" ");
        text.setEmptyValue("");
        append(text, player.hasSpecialMeeple(MeepleKind.LARGE), LARGE_LETTER);
        append(text, player.hasSpecialMeeple(MeepleKind.MAYOR), MAYOR_LETTER);
        append(text, player.hasSpecialMeeple(MeepleKind.BARN), BARN_LETTER);
        append(text, player.hasSpecialMeeple(MeepleKind.WAGON), WAGON_LETTER);
        append(text, player.hasSpecialMeeple(MeepleKind.BUILDER), BUILDER_LETTER);
        append(text, player.hasSpecialMeeple(MeepleKind.PIG), PIG_LETTER);
        append(text, player.hasAbbey(), ABBEY_LETTER);
        return text.toString();
    }

    private static String describeTokens(Player player) {
        StringJoiner text = new StringJoiner(" ");
        text.setEmptyValue("");
        append(text, player.hasKing(), KING_LETTER);
        append(text, player.hasRobber(), ROBBER_LETTER);
        return text.toString();
    }

    private static String describePrisoners(Player player) {
        StringJoiner prisoners = new StringJoiner(", ");
        prisoners.setEmptyValue("-");
        for (Prisoner prisoner : player.getPrisoners()) {
            String kind = prisoner.kind() == MeepleKind.STANDARD ? ""
                    : " " + Messages.get("piece." + prisoner.kind().name().toLowerCase(Locale.ROOT));
            prisoners.add(prisoner.owner().getName() + kind);
        }
        return prisoners.toString();
    }

    private static void append(StringJoiner text, boolean has, String letter) {
        if (has) {
            text.add(letter);
        }
    }

    private static String capitalized(String text) {
        return text.isEmpty() ? text : text.substring(0, 1).toUpperCase(Locale.ROOT) + text.substring(1);
    }
}
