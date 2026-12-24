package carcassonne.view.tertiary;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import javax.swing.BorderFactory;
import javax.swing.ButtonGroup;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JRadioButton;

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
    private static final String TITLE = Messages.get("distribution.title");
    private static final int GRID_WIDTH = 11;
    private static final int GRID_HEIGHT = 3;
    private static final int PADDING = 5;
    private static final int MAX_MULTIPLIER = 6;

    private final TileDistribution distribution;
    private final List<TileQuantityPanel> quantityPanels;
    private final Map<Expansion, JCheckBox> expansionBoxes = new EnumMap<>(Expansion.class);
    private final GameSettings settings;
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

    private int currentQuantity(TileType type) {
        for (TileQuantityPanel panel : quantityPanels) {
            if (panel.getTileType() == type && panel.getQuantity() >= 0) {
                return panel.getQuantity();
            }
        }
        return distribution.getQuantity(type);
    }

    private void buildUI() {
        JPanel mainPanel = createMainPanel();
        GridBagConstraints constraints = createInitialConstraints();

        addTilePanels(mainPanel, constraints);
        addExpansionPanel(mainPanel, constraints);
        addMultiplierPanel(mainPanel, constraints);
        addPresetControls(mainPanel, constraints);
        addActionButtons(mainPanel, constraints);

        getContentPane().add(mainPanel);
        configureWindow();
    }

    private JPanel createMainPanel() {
        JPanel panel = new JPanel();
        panel.setBackground(Color.GRAY);
        panel.setLayout(new GridBagLayout());
        setBackground(Color.GRAY);
        return panel;
    }

    private GridBagConstraints createInitialConstraints() {
        GridBagConstraints constraints = new GridBagConstraints();
        constraints.fill = GridBagConstraints.NONE;
        constraints.gridx = 0;
        constraints.gridy = 0;
        constraints.weightx = 1;
        constraints.weighty = 1;
        return constraints;
    }

    private void addTilePanels(JPanel mainPanel, GridBagConstraints constraints) {
        for (TileType tileType : TileType.selectableTiles()) {
            TileQuantityPanel panel = new TileQuantityPanel(tileType, distribution.getQuantity(tileType), this);
            quantityPanels.add(panel);
            mainPanel.add(panel, constraints);

            constraints.gridx++;
            if (constraints.gridx >= GRID_WIDTH) {
                constraints.gridx = 0;
                constraints.gridy++;
            }
        }
    }

    private void addExpansionPanel(JPanel mainPanel, GridBagConstraints constraints) {
        JPanel panel = new JPanel();
        panel.setBorder(BorderFactory.createLineBorder(Color.DARK_GRAY, 2));
        panel.setBackground(Color.LIGHT_GRAY);
        panel.add(new JLabel(EXPANSIONS_LABEL));
        for (Expansion expansion : Expansion.values()) {
            JCheckBox box = new JCheckBox(expansion.getName(), expansion.isIncludedIn(this::currentQuantity));
            box.setOpaque(false);
            box.addActionListener(_ -> toggleExpansion(expansion, box.isSelected()));
            expansionBoxes.put(expansion, box);
            panel.add(box);
        }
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
                panel.setQuantity(Math.max(0, panel.getQuantity() + (selected ? count : -count)));
            }
        }
        updateStackSizePreview();
    }

    private void addMultiplierPanel(JPanel mainPanel, GridBagConstraints constraints) {
        constraints.gridwidth = 6;
        constraints.fill = GridBagConstraints.HORIZONTAL;
        mainPanel.add(buildMultiplierPanel(), constraints);
    }

    private void addPresetControls(JPanel mainPanel, GridBagConstraints constraints) {
        constraints.gridwidth = 1;
        constraints.gridx = 6;
        constraints.fill = GridBagConstraints.NONE;
        mainPanel.add(createPresetLabel(), constraints);

        constraints.gridwidth = 2;
        constraints.gridx = 7;
        constraints.fill = GridBagConstraints.HORIZONTAL;
        mainPanel.add(createPresetDropdown(), constraints);
    }

    private void addActionButtons(JPanel mainPanel, GridBagConstraints constraints) {
        constraints.gridwidth = 1;
        constraints.gridx = 9;
        constraints.fill = GridBagConstraints.NONE;

        for (JButton button : createActionButtons()) {
            mainPanel.add(button, constraints);
            constraints.gridx++;
        }
    }

    private JPanel buildMultiplierPanel() {
        JPanel panel = new JPanel();
        panel.setBorder(BorderFactory.createLineBorder(Color.DARK_GRAY, 2));
        panel.setBackground(Color.LIGHT_GRAY);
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
        label.setForeground(Color.WHITE);
        label.setFont(label.getFont().deriveFont(java.awt.Font.BOLD));
        label.setVerticalAlignment(javax.swing.SwingConstants.CENTER);
        return label;
    }

    private JComboBox<TileDistributionPreset> createPresetDropdown() {
        JComboBox<TileDistributionPreset> comboBox = new JComboBox<>(TileDistributionPreset.values());
        new PresetDropdownHandler(comboBox, distribution, quantityPanels);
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

    private void configureWindow() {
        setTitle(TITLE);
        setResizable(false);
        pack();
        setSize(getWidth() + PADDING * GRID_WIDTH, getHeight() + PADDING * GRID_HEIGHT);
        setLocationRelativeTo(null);
        setModalityType(ModalityType.APPLICATION_MODAL);
    }
}