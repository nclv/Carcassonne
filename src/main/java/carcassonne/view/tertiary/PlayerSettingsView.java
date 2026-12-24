package carcassonne.view.tertiary;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.util.ArrayList;
import java.util.List;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ButtonGroup;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JRadioButton;
import javax.swing.JSlider;

import carcassonne.model.ai.Difficulty;
import carcassonne.model.terrain.TerrainType;
import carcassonne.settings.GameSettings;
import carcassonne.settings.RuleOption;
import carcassonne.util.Messages;
import carcassonne.util.MinkowskiDistance;
import carcassonne.view.NotifiableView;
import carcassonne.view.menubar.Scoreboard;
import carcassonne.view.util.FixedSizeLabel;
import carcassonne.view.util.MouseClickListener;
import carcassonne.view.util.RoundedPanel;
import carcassonne.view.util.SwingColors;
import carcassonne.view.util.TextScale;

/**
 * All-in-one settings UI for the player settings. This includes the player name, the player type and the number of
 * players.
 * @author Timur Saglam
 */
public class PlayerSettingsView extends JDialog implements NotifiableView {

    // GENERAL:
    private static final long serialVersionUID = -4633728570151183720L;

    // UI LAYOUT:
    private static final int PADDING = 8;
    private static final int CARD_PADDING = 2;
    private static final int PLAYER_LABEL_WIDTH = 75;
    private static final int PLAYER_LABEL_POSITION = 1;
    private static final int BUTTON_HORIZONTAL_STRUT = 81; // leaves room for the difficulty dropdown and keeps the dialog width on macOS!
    private static final int CLOSE_BUTTON_WIDTH = 125;
    private static final int AI_MOVE_DELAY_SLIDER_WIDTH = 280;
    private static final int AI_MOVE_DELAY_VALUE_WIDTH = 40;
    private static final double MILLISECONDS_PER_SECOND = 1000.0;
    private static final String SPACE = " ";

    // TEXT:
    private static final String AESTHETIC = Messages.get("settings.aesthetic");
    private static final String AESTHETIC_TOOL_TIP = Messages.get("settings.aesthetic.tip");
    private static final String AI_MOVE_DELAY = Messages.get("settings.moveDelay");
    private static final String AI_MOVE_DELAY_TOOL_TIP = Messages.get("settings.moveDelay.tip");
    private static final String NO_AI_MOVE_DELAY = Messages.get("settings.moveDelay.none");
    private static final String AI_MOVE_DELAY_FORMAT_KEY = "settings.moveDelay.format";
    private static final String HAND_TOOL_TIP = Messages.get("settings.hand.tip");
    private static final String HAND = Messages.get("settings.hand");
    private static final String MEEPLE_RULES = Messages.get("settings.meepleRules");
    private static final String MEEPLE_RULES_TOOL_TIP = Messages.get("settings.meepleRules.tip");
    private static final String FORTIFYING = SPACE + Messages.get("settings.fortifying");
    private static final String FORTIFYING_TOOL_TIP = Messages.get("settings.fortifying.tip");
    private static final String ENCLAVE = Messages.get("settings.enclave");
    private static final String ENCLAVE_TOOL_TIP = Messages.get("settings.enclave.tip");
    private static final String SCORE_SPLITTING = SPACE + Messages.get("settings.split");
    private static final String SCORE_SPLITTING_TOOL_TIP = Messages.get("settings.split.tip");
    private static final String KING_AND_ROBBER = SPACE + Messages.get("settings.kingAndRobber");
    private static final String KING_AND_ROBBER_TOOL_TIP = Messages.get("settings.kingAndRobber.tip");
    private static final String LEGACY_INNS = SPACE + Messages.get("settings.legacyInns");
    private static final String LEGACY_INNS_TOOL_TIP = Messages.get("settings.legacyInns.tip");
    private static final String HAND_ONE_KEY = "settings.hand.one";
    private static final String HAND_MANY_KEY = "settings.hand.many";
    private static final String CUSTOMIZE = Messages.get("settings.customize");
    private static final String AI_PLAYER = Messages.get("settings.aiPlayer");
    private static final String DIFFICULTY_TOOL_TIP = Messages.get("settings.difficulty.tip");
    private static final String PLAYERS = Messages.get("settings.players");
    private static final String PLAYER_COUNT_KEY = "settings.playerCount";
    private static final String CLOSE = Messages.get("settings.close");
    private static final String TITLE = Messages.get("settings.title");
    private static final String PLAYER_KEY = "settings.player";

    // STATE:
    private final GameSettings settings;
    private final Scoreboard scoreboard;
    private final List<JPanel> playerPanels;
    private final List<JLabel> playerLabels;

    /**
     * Creates the UI and shows it.
     */
    public PlayerSettingsView(GameSettings settings, Scoreboard scoreboard) {
        this.settings = settings;
        this.scoreboard = scoreboard;
        playerPanels = new ArrayList<>();
        playerLabels = new ArrayList<>();
        buildPanels();
        buildWindow();
        settings.addListener(NotifiableView.onEventDispatchThread(this));
    }

    @Override
    public void notifyChange() {
        for (int player = 0; player < GameSettings.MAXIMAL_PLAYERS; player++) {
            JLabel label = new FixedSizeLabel(SPACE + settings.getPlayerName(player), TextScale.scaled(PLAYER_LABEL_WIDTH));
            label.setForeground(SwingColors.of(settings.getPlayerColor(player)));
            if (playerLabels.size() == GameSettings.MAXIMAL_PLAYERS) {
                playerPanels.get(player).remove(playerLabels.remove(player));
            }
            playerPanels.get(player).add(label, PLAYER_LABEL_POSITION);
            playerLabels.add(player, label);
        }
        validate();
    }

    private void addWithBox(JPanel panel, JComponent component) {
        panel.add(component);
        panel.add(Box.createRigidArea(new Dimension(0, PADDING)));
    }

    private void buildPanels() {
        JPanel mainPanel = new JPanel();
        mainPanel.setBackground(Color.LIGHT_GRAY);
        mainPanel.setBorder(BorderFactory.createEmptyBorder(PADDING, PADDING, PADDING, PADDING));
        BoxLayout layout = new BoxLayout(mainPanel, BoxLayout.Y_AXIS);
        mainPanel.setLayout(layout);
        addWithBox(mainPanel, createPlayerNumberPanel());
        addWithBox(mainPanel, createHandOfTilePanel());
        addWithBox(mainPanel, createPlayerPanel());
        addWithBox(mainPanel, createAIAestheticPanel());
        addWithBox(mainPanel, createAIMoveDelayPanel());
        addWithBox(mainPanel, createPlacementRulePanel());
        addWithBox(mainPanel, createScoreSplittingPanel());
        addWithBox(mainPanel, createKingAndRobberPanel());
        addWithBox(mainPanel, createLegacyInnsPanel());
        addWithBox(mainPanel, createDualPanel());
        mainPanel.add(createCloseButton());
        getContentPane().add(mainPanel);
    }

    private void buildWindow() {
        setTitle(TITLE);
        setResizable(false);
        setModalityType(ModalityType.APPLICATION_MODAL);
        pack();
        setLocationRelativeTo(null);
    }

    private void createAIAestheticButton(MinkowskiDistance distanceMeasure, JPanel panel, ButtonGroup group) {
        JRadioButton button = new JRadioButton(distanceMeasure.getDescription());
        button.setSelected(settings.getDistanceMeasure() == distanceMeasure);
        button.addMouseListener((MouseClickListener) _ -> settings.setDistanceMeasure(distanceMeasure));
        group.add(button);
        panel.add(button);
    }

    private JPanel createAIAestheticPanel() {
        JPanel panel = createBasicPanel(AESTHETIC);
        panel.setToolTipText(AESTHETIC_TOOL_TIP);
        ButtonGroup group = new ButtonGroup();
        for (MinkowskiDistance distanceMeasure : MinkowskiDistance.values()) {
            createAIAestheticButton(distanceMeasure, panel, group);
        }
        return panel;
    }

    private JPanel createAIMoveDelayPanel() {
        JPanel panel = createBasicPanel(AI_MOVE_DELAY);
        panel.setToolTipText(AI_MOVE_DELAY_TOOL_TIP);
        int stepInMilliseconds = GameSettings.AI_MOVE_DELAY_STEP_IN_MILLISECONDS;
        JSlider slider = new JSlider(0, GameSettings.MAXIMAL_AI_MOVE_DELAY_IN_MILLISECONDS / stepInMilliseconds,
                settings.getAIMoveDelay() / stepInMilliseconds);
        slider.setOpaque(false);
        slider.setSnapToTicks(true);
        slider.setMinorTickSpacing(1);
        slider.setPreferredSize(new Dimension(AI_MOVE_DELAY_SLIDER_WIDTH, slider.getPreferredSize().height));
        JLabel valueLabel = new FixedSizeLabel(describeAIMoveDelay(settings.getAIMoveDelay()), TextScale.scaled(AI_MOVE_DELAY_VALUE_WIDTH));
        slider.addChangeListener(_ -> {
            int delayInMilliseconds = slider.getValue() * stepInMilliseconds;
            settings.setAIMoveDelay(delayInMilliseconds);
            valueLabel.setText(describeAIMoveDelay(delayInMilliseconds));
        });
        panel.add(slider);
        panel.add(valueLabel);
        return panel;
    }

    private JPanel createBasicPanel() {
        JPanel panel = new RoundedPanel();
        panel.setLayout(new FlowLayout(FlowLayout.LEFT));
        panel.setBorder(BorderFactory.createEmptyBorder(CARD_PADDING, CARD_PADDING, CARD_PADDING, CARD_PADDING));
        return panel;
    }

    private JPanel createBasicPanel(String labelText) {
        JPanel panel = createBasicPanel();
        panel.add(embolden(new JLabel(labelText + SPACE)));
        return panel;
    }

    private JPanel createCloseButton() {
        JButton closeButton = new JButton(CLOSE);
        closeButton.addActionListener(_ -> dispose());
        closeButton.setPreferredSize(new Dimension(TextScale.scaled(CLOSE_BUTTON_WIDTH), closeButton.getPreferredSize().height));
        JPanel buttonPanel = new JPanel();
        buttonPanel.setOpaque(false);
        buttonPanel.add(closeButton); // Weirdly, the button needs to be in a panel, or it will not be centered.
        return buttonPanel;
    }

    private JPanel createDualPanel() {
        JPanel dualPanel = new JPanel();
        dualPanel.setOpaque(false);
        dualPanel.setLayout(new BoxLayout(dualPanel, BoxLayout.X_AXIS));
        dualPanel.add(createFortificationPanel());
        dualPanel.add(Box.createRigidArea(new Dimension(PADDING, 0)));
        dualPanel.add(createEnclavePanel());
        return dualPanel;
    }

    private JPanel createFortificationPanel() {
        JPanel panel = createBasicPanel(FORTIFYING);
        panel.setToolTipText(FORTIFYING_TOOL_TIP);
        JCheckBox checkBox = new JCheckBox();
        checkBox.setSelected(settings.isAllowingFortifying());
        checkBox.addActionListener(_ -> settings.setAllowFortifying(checkBox.isSelected()));
        panel.add(checkBox);
        return panel;
    }

    private JPanel createEnclavePanel() {
        JPanel panel = createBasicPanel(ENCLAVE);
        panel.setToolTipText(ENCLAVE_TOOL_TIP);
        JCheckBox checkBox = new JCheckBox();
        checkBox.setSelected(settings.isAllowingEnclaves());
        checkBox.addActionListener(_ -> settings.setAllowEnclaves(checkBox.isSelected()));
        panel.add(checkBox);
        return panel;
    }

    private JPanel createLegacyInnsPanel() {
        JPanel panel = createBasicPanel(LEGACY_INNS);
        panel.setToolTipText(LEGACY_INNS_TOOL_TIP);
        JCheckBox checkBox = new JCheckBox();
        checkBox.setSelected(settings.isEnabled(RuleOption.LEGACY_INNS_AND_CATHEDRALS));
        checkBox.addActionListener(_ -> settings.setEnabled(RuleOption.LEGACY_INNS_AND_CATHEDRALS, checkBox.isSelected()));
        panel.add(checkBox);
        return panel;
    }

    private JPanel createKingAndRobberPanel() {
        JPanel panel = createBasicPanel(KING_AND_ROBBER);
        panel.setToolTipText(KING_AND_ROBBER_TOOL_TIP);
        JCheckBox checkBox = new JCheckBox();
        checkBox.setSelected(settings.isKingAndRobber());
        checkBox.addActionListener(_ -> settings.setKingAndRobber(checkBox.isSelected()));
        panel.add(checkBox);
        return panel;
    }

    private JPanel createScoreSplittingPanel() {
        JPanel panel = createBasicPanel(SCORE_SPLITTING);
        panel.setToolTipText(SCORE_SPLITTING_TOOL_TIP);
        JCheckBox checkBox = new JCheckBox();
        checkBox.setSelected(settings.getSplitPatternScore());
        checkBox.addActionListener(_ -> settings.setSplitPatternScore(checkBox.isSelected()));
        panel.add(checkBox);
        return panel;
    }

    private void createHandOfTileButton(int numberOfTiles, JPanel panel, ButtonGroup group) {
        String description = Messages.format(numberOfTiles == 1 ? HAND_ONE_KEY : HAND_MANY_KEY, numberOfTiles);
        JRadioButton button = new JRadioButton(description);
        button.setSelected(settings.getTilesPerPlayer() == numberOfTiles);
        button.addMouseListener((MouseClickListener) _ -> settings.setTilesPerPlayer(numberOfTiles));
        group.add(button);
        panel.add(button);
    }

    private JPanel createHandOfTilePanel() {
        JPanel panel = createBasicPanel(HAND);
        panel.setToolTipText(HAND_TOOL_TIP);
        ButtonGroup group = new ButtonGroup();
        for (int tiles = 1; tiles <= GameSettings.MAXIMAL_TILES_ON_HAND; tiles++) {
            createHandOfTileButton(tiles, panel, group);
        }
        return panel;
    }

    private void createPlacementRuleButton(TerrainType type, JPanel panel) {
        JCheckBox button = new JCheckBox(type.toReadableString());
        button.setSelected(settings.getMeepleRule(type));
        button.addMouseListener((MouseClickListener) _ -> settings.toggleMeepleRule(type));
        panel.add(button);
    }

    private JPanel createPlacementRulePanel() {
        JPanel panel = createBasicPanel(MEEPLE_RULES);
        panel.setToolTipText(MEEPLE_RULES_TOOL_TIP);
        for (TerrainType type : TerrainType.basicTerrain()) {
            createPlacementRuleButton(type, panel);
        }
        return panel;
    }

    private void createPlayerNumberButton(int numberOfPlayers, JPanel panel, ButtonGroup group) {
        JRadioButton button = new JRadioButton(Messages.format(PLAYER_COUNT_KEY, numberOfPlayers));
        button.setSelected(settings.getNumberOfPlayers() == numberOfPlayers);
        button.addMouseListener((MouseClickListener) _ -> settings.setNumberOfPlayers(numberOfPlayers));
        group.add(button);
        panel.add(button);
    }

    private JPanel createPlayerNumberPanel() {
        JPanel panel = createBasicPanel(PLAYERS);
        ButtonGroup group = new ButtonGroup();
        for (int numberOfPlayers = 2; numberOfPlayers <= GameSettings.MAXIMAL_PLAYERS; numberOfPlayers++) {
            createPlayerNumberButton(numberOfPlayers, panel, group);
        }
        return panel;
    }

    private JPanel createPlayerPanel() {
        JPanel playerPanel = createBasicPanel();
        playerPanel.setLayout(new BoxLayout(playerPanel, BoxLayout.Y_AXIS));
        for (int i = 0; i < GameSettings.MAXIMAL_PLAYERS; i++) {
            playerPanel.add(createPlayerRow(i));
        }
        notifyChange(); // set label text and color
        return playerPanel;
    }

    private JPanel createPlayerRow(int playerNumber) {
        JPanel panel = new JPanel();
        playerPanels.add(panel);
        panel.setLayout(new FlowLayout(FlowLayout.LEFT));
        panel.setOpaque(false);
        panel.add(embolden(new JLabel(Messages.format(PLAYER_KEY, playerNumber + 1))));
        JComboBox<Difficulty> difficultyDropdown = new JComboBox<>(Difficulty.values());
        difficultyDropdown.setSelectedItem(settings.getDifficulty(playerNumber));
        difficultyDropdown.setEnabled(settings.isPlayerComputerControlled(playerNumber));
        difficultyDropdown.setToolTipText(DIFFICULTY_TOOL_TIP);
        difficultyDropdown.addActionListener(_ -> settings.setDifficulty((Difficulty) difficultyDropdown.getSelectedItem(), playerNumber));
        JCheckBox checkBox = new JCheckBox(AI_PLAYER);
        checkBox.setSelected(settings.isPlayerComputerControlled(playerNumber));
        checkBox.addActionListener(_ -> {
            settings.setPlayerComputerControlled(checkBox.isSelected(), playerNumber);
            difficultyDropdown.setEnabled(checkBox.isSelected()); // difficulty only applies to AI players!
        });
        panel.add(checkBox);
        panel.add(difficultyDropdown);
        panel.add(Box.createHorizontalStrut(TextScale.scaled(BUTTON_HORIZONTAL_STRUT)));
        JButton configurationButton = new JButton(CUSTOMIZE);
        configurationButton.addActionListener(scoreboard.getSettingsListener(playerNumber));
        panel.add(configurationButton);
        return panel;
    }

    private static String describeAIMoveDelay(int delayInMilliseconds) {
        if (delayInMilliseconds == 0) {
            return NO_AI_MOVE_DELAY;
        }
        return Messages.format(AI_MOVE_DELAY_FORMAT_KEY, delayInMilliseconds / MILLISECONDS_PER_SECOND);
    }

    private JLabel embolden(JLabel label) {
        Font font = label.getFont();
        label.setFont(font.deriveFont(font.getStyle() | Font.BOLD));
        return label;
    }
}
