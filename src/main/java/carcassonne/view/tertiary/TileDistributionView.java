package carcassonne.view.tertiary;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GraphicsEnvironment;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import javax.swing.BorderFactory;
import javax.swing.ButtonGroup;
import javax.swing.DefaultListCellRenderer;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JRadioButton;
import javax.swing.JScrollPane;

import carcassonne.model.tile.Expansion;
import carcassonne.model.tile.TileDistribution;
import carcassonne.model.tile.TileDistributionPreset;
import carcassonne.model.tile.TileType;
import carcassonne.settings.GameSettings;
import carcassonne.util.Messages;
import carcassonne.view.util.MouseClickListener;
import carcassonne.view.util.TextScale;
import carcassonne.view.util.ThreadingUtil;

/**
 * User interface that shows all tiles and how often they are used in a standard game.
 * @author Timur Saglam
 */
public class TileDistributionView extends JDialog {
    private static final long serialVersionUID = 1805511300999150753L;
    private static final String MULTIPLIER_LABEL = Messages.get("distribution.multiplier") + " ";
    private static final String STACK_SIZE_PREFIX = "\t ";
    private static final String STACK_SIZE_KEY = "distribution.stackSize";
    private static final String PRESETS_LABEL = Messages.get("distribution.presets");
    private static final String EXPANSIONS_LABEL = Messages.get("distribution.expansions");
    private static final String SHUFFLE = Messages.get("distribution.shuffle");
    private static final String ACCEPT = Messages.get("distribution.accept");
    private static final String GROUP_BASE = Messages.get("distribution.group.base");
    private static final String GROUP_CUSTOM = Messages.get("distribution.group.custom");
    private static final String SHOW_CUSTOM = Messages.get("distribution.showCustom");
    private static final String SHOW_CUSTOM_TIP = Messages.get("distribution.showCustom.tip");
    private static final String PRESET_PLACEHOLDER = Messages.get("distribution.presetPlaceholder");
    private static final int CUSTOM_GROUP = Expansion.values().length + 1;
    private static final String TITLE = Messages.get("distribution.title");
    private static final int GRID_WIDTH = 11;
    private static final int SCROLL_STEP = 24;
    private static final int SCREEN_SHARE_PERCENT = 90;
    private static final int PADDING = 3;
    private static final int ROW_GAP = 16;
    private static final int MAX_MULTIPLIER = 6;

    private final TileDistribution distribution;
    private final List<TileQuantityPanel> quantityPanels;
    private final Map<Expansion, JCheckBox> expansionBoxes = new EnumMap<>(Expansion.class);
    private final GameSettings settings;
    private final Set<TileType> baseTiles = baseGameTiles();
    private JPanel tilePanel;
    private boolean showCustomTiles;
    private int stackSizeMultiplier;
    private JLabel stackSizeLabel;

    /**
     * Creates the UI and shows it.
     * @param settings are the game settings.
     */
    public TileDistributionView(GameSettings settings) {
        this.settings = settings;
        distribution = settings.getTileDistribution();
        distribution.createBackup();
        quantityPanels = new ArrayList<>();
        stackSizeMultiplier = settings.getStackSizeMultiplier();
        buildUI();
        setupWindowListeners();
    }

    /**
     * Recalculates the stack size preview.
     */
    public void updateStackSizePreview() {
        if (stackSizeLabel != null) {
            int totalSize = calculateTotalStackSize(stackSizeMultiplier);
            stackSizeLabel.setText(STACK_SIZE_PREFIX + Messages.format(STACK_SIZE_KEY, totalSize));
            expansionBoxes.forEach((expansion, box) -> box.setSelected(expansion.isIncludedIn(this::currentQuantity)));
            validate();
        }
    }

    private static Set<TileType> baseGameTiles() {
        TileDistribution official = new TileDistribution();
        TileDistributionPreset.OFFICIAL.applyTo(official);
        Set<TileType> types = EnumSet.noneOf(TileType.class);
        for (TileType type : TileType.selectableTiles()) {
            if (official.getQuantity(type) > 0) {
                types.add(type);
            }
        }
        return types;
    }

    private int currentQuantity(TileType type) {
        for (TileQuantityPanel panel : quantityPanels) {
            if (panel.getTileType() == type && panel.getQuantity() >= 0) {
                return panel.getQuantity();
            }
        }
        return distribution.getQuantity(type);
    }

    private void buildUI() {
        tilePanel = createMainPanel();
        createTilePanels();
        layoutTiles();
        JScrollPane scrollPane = new JScrollPane(tilePanel);
        scrollPane.setBorder(null);
        scrollPane.getViewport().setBackground(Color.GRAY);
        scrollPane.getVerticalScrollBar().setUnitIncrement(TextScale.scaled(SCROLL_STEP));

        JPanel controlPanel = createMainPanel();
        GridBagConstraints constraints = createInitialConstraints();
        addExpansionPanel(controlPanel, constraints);
        addMultiplierPanel(controlPanel, constraints);
        addPresetAndActionRow(controlPanel, constraints);

        getContentPane().add(scrollPane, BorderLayout.CENTER);
        getContentPane().add(controlPanel, BorderLayout.SOUTH);
        configureWindow(scrollPane);
    }

    private JPanel createMainPanel() {
        JPanel panel = new JPanel();
        panel.setBackground(Color.LIGHT_GRAY);
        panel.setLayout(new GridBagLayout());
        panel.setBorder(BorderFactory.createEmptyBorder(PADDING, PADDING, PADDING, PADDING));
        setBackground(Color.LIGHT_GRAY);
        return panel;
    }

    private GridBagConstraints createInitialConstraints() {
        GridBagConstraints constraints = new GridBagConstraints();
        constraints.fill = GridBagConstraints.NONE;
        constraints.gridx = 0;
        constraints.gridy = 0;
        constraints.weightx = 1;
        constraints.weighty = 1;
        constraints.insets = new Insets(PADDING, PADDING, PADDING, PADDING);
        return constraints;
    }

    private void createTilePanels() {
        for (TileType tileType : TileType.selectableTiles()) {
            quantityPanels.add(new TileQuantityPanel(tileType, distribution.getQuantity(tileType), this));
        }
        quantityPanels.sort(Comparator.comparingInt(it -> groupOf(it.getTileType()))); // stable: keeps the order within a group
    }

    // 0 is the base game, then one group per expansion, the last group is for tiles that no official set has
    private int groupOf(TileType type) {
        if (baseTiles.contains(type)) {
            return 0;
        }
        for (Expansion expansion : Expansion.values()) {
            if (expansion.getTiles().containsKey(type)) {
                return 1 + expansion.ordinal();
            }
        }
        return CUSTOM_GROUP;
    }

    private String groupName(int group) {
        if (group == 0) {
            return GROUP_BASE;
        }
        return group == CUSTOM_GROUP ? GROUP_CUSTOM : Expansion.values()[group - 1].getName();
    }

    // shows the tiles under a heading per group, without the custom tiles that are unused unless asked for
    private void layoutTiles() {
        tilePanel.removeAll();
        GridBagConstraints constraints = createInitialConstraints();
        int lastGroup = -1;
        for (TileQuantityPanel panel : quantityPanels) {
            int group = groupOf(panel.getTileType());
            if (group == CUSTOM_GROUP && !showCustomTiles && panel.getQuantity() == 0) {
                continue;
            }
            if (group != lastGroup) {
                lastGroup = group;
                if (constraints.gridx != 0) {
                    constraints.gridx = 0;
                    constraints.gridy++;
                }
                constraints.gridwidth = GRID_WIDTH;
                constraints.fill = GridBagConstraints.HORIZONTAL;
                tilePanel.add(createGroupLabel(groupName(group)), constraints);
                constraints.gridy++;
                constraints.gridwidth = 1;
                constraints.fill = GridBagConstraints.NONE;
            }
            tilePanel.add(panel, constraints);
            constraints.gridx++;
            if (constraints.gridx >= GRID_WIDTH) {
                constraints.gridx = 0;
                constraints.gridy++;
            }
        }
        tilePanel.revalidate();
        tilePanel.repaint();
    }

    private JLabel createGroupLabel(String text) {
        JLabel label = new JLabel(text);
        label.setForeground(Color.WHITE);
        label.setFont(label.getFont().deriveFont(java.awt.Font.BOLD));
        label.setBorder(BorderFactory.createEmptyBorder(PADDING, PADDING, 0, 0));
        return label;
    }

    private void addExpansionPanel(JPanel mainPanel, GridBagConstraints constraints) {
        JPanel panel = new JPanel();
        panel.setBorder(BorderFactory.createLineBorder(Color.DARK_GRAY, 2));
        panel.setBackground(Color.LIGHT_GRAY);
        panel.add(new JLabel(EXPANSIONS_LABEL));
        for (Expansion expansion : Expansion.values()) {
            JCheckBox box = new JCheckBox(expansion.getName(), expansion.isIncludedIn(this::currentQuantity));
            box.setOpaque(false);
            box.setToolTipText(expansion.getTip());
            box.addActionListener(_ -> toggleExpansion(expansion, box.isSelected()));
            expansionBoxes.put(expansion, box);
            panel.add(box);
        }
        JCheckBox customBox = new JCheckBox(SHOW_CUSTOM, showCustomTiles);
        customBox.setOpaque(false);
        customBox.setToolTipText(SHOW_CUSTOM_TIP);
        customBox.addActionListener(_ -> {
            showCustomTiles = customBox.isSelected();
            layoutTiles();
        });
        panel.add(customBox);
        constraints.gridx = 0;
        constraints.gridy++;
        constraints.gridwidth = GRID_WIDTH;
        constraints.fill = GridBagConstraints.HORIZONTAL;
        mainPanel.add(panel, constraints);
        constraints.gridy++;
    }

    private void toggleExpansion(Expansion expansion, boolean selected) {
        for (TileQuantityPanel panel : quantityPanels) {
            Integer count = expansion.getTiles().get(panel.getTileType());
            if (count != null && panel.getQuantity() >= 0) {
                int previous = panel.getQuantity();
                panel.setQuantity(Math.max(0, previous + (selected ? count : -count)));
                panel.highlightChange(previous, panel.getQuantity());
            }
        }
        updateStackSizePreview();
    }

    private void addMultiplierPanel(JPanel mainPanel, GridBagConstraints constraints) {
        constraints.gridx = 0;
        constraints.gridwidth = GRID_WIDTH;
        constraints.fill = GridBagConstraints.HORIZONTAL;
        mainPanel.add(buildMultiplierPanel(), constraints);
        constraints.gridy++;
    }

    // a row of its own, so that the controls keep their size when the text is large or the language is long
    private void addPresetAndActionRow(JPanel mainPanel, GridBagConstraints constraints) {
        JPanel row = new JPanel(new FlowLayout(FlowLayout.CENTER, TextScale.scaled(ROW_GAP), 0));
        row.setOpaque(false);
        row.add(createPresetLabel());
        row.add(createPresetDropdown());
        createActionButtons().forEach(row::add);
        constraints.gridx = 0;
        constraints.gridwidth = GRID_WIDTH;
        constraints.fill = GridBagConstraints.HORIZONTAL;
        mainPanel.add(row, constraints);
    }

    private JPanel buildMultiplierPanel() {
        JPanel panel = new JPanel();
        panel.setOpaque(false);
        panel.setBorder(BorderFactory.createEmptyBorder(PADDING, PADDING, PADDING, PADDING));
        panel.add(new JLabel(MULTIPLIER_LABEL));

        ButtonGroup buttonGroup = new ButtonGroup();
        stackSizeLabel = new JLabel();
        Dimension size = new Dimension(TextScale.scaled(160), TextScale.scaled(24));
        stackSizeLabel.setPreferredSize(size);
        stackSizeLabel.setMinimumSize(size);
        stackSizeLabel.setMaximumSize(size);
        updateStackSizePreview();

        for (int multiplier = 1; multiplier <= MAX_MULTIPLIER; multiplier++) {
            addMultiplierButton(panel, buttonGroup, multiplier);
        }

        panel.add(stackSizeLabel);
        return panel;
    }

    private void addMultiplierButton(JPanel panel, ButtonGroup buttonGroup, int multiplier) {
        JRadioButton button = new JRadioButton(multiplier + "x");
        button.setSelected(settings.getStackSizeMultiplier() == multiplier);
        button.addMouseListener((MouseClickListener) _ -> {
            stackSizeMultiplier = multiplier;
            updateStackSizePreview();
        });
        buttonGroup.add(button);
        panel.add(button);
    }

    private JLabel createPresetLabel() {
        JLabel label = new JLabel(PRESETS_LABEL);
        label.setFont(label.getFont().deriveFont(java.awt.Font.BOLD));
        label.setVerticalAlignment(javax.swing.SwingConstants.CENTER);
        return label;
    }

    private JComboBox<TileDistributionPreset> createPresetDropdown() {
        JComboBox<TileDistributionPreset> comboBox = new JComboBox<>(TileDistributionPreset.values());
        comboBox.setSelectedItem(null); // the distribution is not necessarily one of the presets
        comboBox.setRenderer(new DefaultListCellRenderer() {
            private static final long serialVersionUID = 1L;

            @Override
            public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean selected, boolean focused) {
                return super.getListCellRendererComponent(list, value == null ? PRESET_PLACEHOLDER : value, index, selected, focused);
            }
        });
        new PresetDropdownHandler(comboBox, distribution, quantityPanels, this::layoutTiles);
        return comboBox;
    }

    private List<JButton> createActionButtons() {
        JButton shuffleButton = createShuffleButton();
        JButton acceptButton = createAcceptButton();
        return List.of(shuffleButton, acceptButton);
    }

    private JButton createShuffleButton() {
        JButton button = new JButton(SHUFFLE);
        button.addMouseListener((MouseClickListener) _ -> ThreadingUtil.runAndCallback(() -> {
            applyUserChangesToDistribution();
            distribution.shuffle();
        }, this::updateFromDistribution));
        return button;
    }

    private JButton createAcceptButton() {
        JButton button = new JButton(ACCEPT);
        button.addMouseListener((MouseClickListener) _ -> {
            dispose();
            ThreadingUtil.runInBackground(() -> {
                settings.setStackSizeMultiplier(stackSizeMultiplier);
                applyUserChangesToDistribution();
            });
        });
        return button;
    }

    private void applyUserChangesToDistribution() {
        for (TileQuantityPanel panel : quantityPanels) {
            int quantity = panel.getQuantity();
            if (quantity >= 0) {
                distribution.setQuantity(panel.getTileType(), quantity);
            }
        }
    }

    private void updateFromDistribution() {
        for (TileQuantityPanel panel : quantityPanels) {
            panel.setQuantity(distribution.getQuantity(panel.getTileType()));
        }
        layoutTiles();
    }

    private int calculateTotalStackSize(int multiplier) {
        int totalSize = 0;
        for (TileQuantityPanel panel : quantityPanels) {
            int quantity = panel.getQuantity();
            if (quantity >= 0) {
                totalSize += quantity;
            } else {
                totalSize += distribution.getQuantity(panel.getTileType());
            }
        }
        return totalSize * multiplier;
    }

    private void setupWindowListeners() {
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent event) {
                distribution.restoreLastBackup();
            }

            @Override
            public void windowActivated(WindowEvent event) {
                distribution.createBackup();
                updateFromDistribution();
            }
        });
    }

    private void configureWindow(JScrollPane scrollPane) {
        setTitle(TITLE);
        setResizable(true);
        pack();
        Rectangle screen = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        int width = getWidth() + scrollPane.getVerticalScrollBar().getPreferredSize().width + PADDING * GRID_WIDTH;
        setSize(Math.min(width, screen.width * SCREEN_SHARE_PERCENT / 100), Math.min(getHeight(), screen.height * SCREEN_SHARE_PERCENT / 100));
        setLocationRelativeTo(null);
        setModalityType(ModalityType.APPLICATION_MODAL);
    }
}