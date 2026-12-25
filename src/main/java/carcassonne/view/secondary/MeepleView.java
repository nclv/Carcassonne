package carcassonne.view.secondary;

import java.awt.Color;
import java.awt.GridBagConstraints;
import java.awt.GridLayout;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;

import javax.swing.ButtonGroup;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JPanel;
import javax.swing.JToggleButton;

import carcassonne.control.ControllerFacade;
import carcassonne.model.MeepleKind;
import carcassonne.model.Player;
import carcassonne.model.grid.GridDirection;
import carcassonne.model.terrain.TerrainType;
import carcassonne.model.tile.Tile;
import carcassonne.settings.GameSettings;
import carcassonne.util.Messages;
import carcassonne.view.image.ImageLoadingUtil;
import carcassonne.view.image.PieceIcons;
import carcassonne.view.main.MainView;
import carcassonne.view.util.MouseClickListener;
import carcassonne.view.util.PieceChoice;
import carcassonne.view.util.SwingColors;
import carcassonne.view.util.TextScale;
import carcassonne.view.util.TowerChoice;

/**
 * A view for the placement of Meeples on the Tile that was placed previously.
 * @author Timur Saglam
 */
public class MeepleView extends SecondaryView {
    private static final long serialVersionUID = 1449264387665531286L;
    private static final String PIECE_KEY = "piece.";
    private static final String COMPANION_KEY = "piece.companion";
    private static final int PIECE_COLUMNS = 3;
    private static final int PIECE_GAP = 2;
    private static final int PIECE_ICON_SIZE = 20;
    private Map<GridDirection, PlacementButton> meepleButtons;
    private Map<MeepleKind, JToggleButton> pieceButtons;
    private JPanel piecePanel;
    private JCheckBox companionBox;
    private JPanel towerPanel;
    private JToggleButton floorButton;
    private JToggleButton towerMeepleButton;
    private final Map<TerrainType, ImageIcon> meepleIcons;
    private Color defaultButtonColor;
    private Tile tile;

    /**
     * Creates the view.
     * @param controller is the game controller.
     * @param ui is the main view.
     */
    public MeepleView(ControllerFacade controller, MainView ui) {
        super(controller, ui);
        meepleIcons = new EnumMap<>(TerrainType.class);
        buildButtonSkip();
        buildButtonGrid();
        buildPieceSelector();
        buildTowerSelector();
        pack();
    }

    /**
     * Sets the tile of the view, updates the view and then makes it visible. Should be called to show the view. The method
     * implements the template method pattern using the method <code>update()</code>.
     * @param tile sets the tile.
     * @param currentPlayer sets the color scheme according to the player.
     */
    public void setTile(Tile tile, Player currentPlayer) {
        if (tile == null) {
            throw new IllegalArgumentException("Tried to set the tile of the " + getClass().getSimpleName() + " to null.");
        }
        this.tile = tile;
        setCurrentPlayer(currentPlayer);
        updatePieceSelector();
        updatePlacementButtons();
        showUI();
    }

    // build button grid
    private void buildButtonGrid() {
        GridBagConstraints constraints = new GridBagConstraints();
        constraints.fill = GridBagConstraints.BOTH;
        constraints.gridwidth = 1;
        constraints.weightx = 1; // the wider piece selector below must not stretch only the last column
        meepleButtons = new EnumMap<>(GridDirection.class);
        int index = 0;
        for (GridDirection direction : GridDirection.byRow()) {
            PlacementButton button = new PlacementButton(controller, direction);
            button.setToolTipText(Messages.format("meeple.place", direction.toReadableString()));
            constraints.gridx = index % 3; // from 0 to 2
            constraints.gridy = index / 3 + 1; // from 1 to 3
            dialogPanel.add(button, constraints);
            meepleButtons.put(direction, button);
            index++;
        }
    }

    private void buildPieceSelector() {
        pieceButtons = new EnumMap<>(MeepleKind.class);
        piecePanel = new JPanel(new GridLayout(0, PIECE_COLUMNS, PIECE_GAP, PIECE_GAP));
        piecePanel.setOpaque(false);
        ButtonGroup group = new ButtonGroup();
        for (MeepleKind kind : MeepleKind.values()) {
            if (kind.isCompanion()) {
                continue; // the builder and the pig are chosen with the checkbox
            }
            String key = PIECE_KEY + kind.name().toLowerCase(Locale.ROOT);
            JToggleButton button = new JToggleButton(Messages.get(key));
            button.setToolTipText(Messages.get(key + ".tip"));
            button.setFocusable(false);
            button.addActionListener(_ -> {
                PieceChoice.set(kind);
                updatePlacementButtons();
            });
            group.add(button);
            piecePanel.add(button);
            pieceButtons.put(kind, button);
        }
        GridBagConstraints constraints = new GridBagConstraints();
        constraints.fill = GridBagConstraints.BOTH;
        constraints.gridwidth = 3;
        constraints.gridx = 0;
        constraints.gridy = 4;
        dialogPanel.add(piecePanel, constraints);
        companionBox = new JCheckBox(Messages.get(COMPANION_KEY));
        companionBox.setToolTipText(Messages.get(COMPANION_KEY + ".tip"));
        companionBox.setOpaque(false);
        companionBox.setFocusable(false);
        companionBox.addActionListener(_ -> {
            PieceChoice.setWithCompanion(companionBox.isSelected());
            updatePlacementButtons();
        });
        constraints.gridy = 5;
        dialogPanel.add(companionBox, constraints);
    }

    // offers the pieces of the player and keeps the choice on one of them
    private void updatePieceSelector() {
        int offered = 0;
        MeepleKind fallback = null;
        PieceChoice.set(MeepleKind.STANDARD); // every placement starts with the standard meeple
        for (MeepleKind kind : MeepleKind.values()) {
            if (kind.isCompanion()) {
                continue;
            }
            boolean has = currentPlayer.hasMeeple(kind);
            pieceButtons.get(kind).setVisible(has);
            if (PieceIcons.hasIcon(kind)) {
                pieceButtons.get(kind)
                        .setIcon(PieceIcons.scalable(kind, SwingColors.of(currentPlayer.getColor()), TextScale.scaled(PIECE_ICON_SIZE)));
            }
            if (has) {
                offered++;
                fallback = fallback == null ? kind : fallback;
            }
        }
        if (fallback != null && !currentPlayer.hasMeeple(PieceChoice.get())) {
            PieceChoice.set(fallback);
        }
        pieceButtons.get(PieceChoice.get()).setSelected(true);
        piecePanel.setVisible(offered > 1); // nothing to choose with only standard meeples
        PieceChoice.setWithCompanion(false); // every placement starts without builder or pig
        companionBox.setSelected(false);
        companionBox.setVisible(currentPlayer.hasSpecialMeeple(MeepleKind.BUILDER) || currentPlayer.hasSpecialMeeple(MeepleKind.PIG));
        updateTowerSelector();
        pack();
    }

    // offers to build a floor or to put a meeple on a tower instead of placing a meeple, in games with towers
    private void buildTowerSelector() {
        towerPanel = new JPanel(new GridLayout(1, 2, PIECE_GAP, PIECE_GAP));
        towerPanel.setOpaque(false);
        floorButton = new JToggleButton();
        towerMeepleButton = new JToggleButton();
        connectTowerButton(floorButton, TowerChoice.Action.FLOOR, towerMeepleButton);
        connectTowerButton(towerMeepleButton, TowerChoice.Action.MEEPLE, floorButton);
        towerPanel.add(floorButton);
        towerPanel.add(towerMeepleButton);
        GridBagConstraints constraints = new GridBagConstraints();
        constraints.fill = GridBagConstraints.BOTH;
        constraints.gridwidth = 3;
        constraints.gridx = 0;
        constraints.gridy = 6;
        dialogPanel.add(towerPanel, constraints);
    }

    // the buttons exclude each other, and a second click on the selected one takes the choice back
    private static void connectTowerButton(JToggleButton button, TowerChoice.Action action, JToggleButton other) {
        button.setFocusable(false);
        button.addActionListener(_ -> {
            if (button.isSelected()) {
                other.setSelected(false);
                TowerChoice.set(action);
            } else {
                TowerChoice.set(TowerChoice.Action.NONE);
            }
        });
    }

    private void updateTowerSelector() {
        TowerChoice.set(TowerChoice.Action.NONE);
        floorButton.setSelected(false);
        towerMeepleButton.setSelected(false);
        towerPanel.setVisible(currentPlayer.isTowerGame());
        floorButton.setText(Messages.format("tower.floor", currentPlayer.getTowerFloors()));
        floorButton.setToolTipText(Messages.get("tower.floor.tip"));
        floorButton.setEnabled(currentPlayer.getTowerFloors() > 0);
        towerMeepleButton.setText(Messages.get("tower.meeple"));
        towerMeepleButton.setToolTipText(Messages.get("tower.meeple.tip"));
        towerMeepleButton.setEnabled(currentPlayer.hasMeeple(MeepleKind.STANDARD) || currentPlayer.hasMeeple(MeepleKind.LARGE));
    }

    @Override
    public void setVisible(boolean visible) {
        if (!visible) {
            TowerChoice.set(TowerChoice.Action.NONE); // the click on the board places a tile again
        }
        super.setVisible(visible);
    }

    private void buildButtonSkip() {
        JButton buttonSkip = new JButton(ImageLoadingUtil.SKIP.createHighDpiImageIcon());
        buttonSkip.setToolTipText(Messages.get("meeple.skip"));
        defaultButtonColor = buttonSkip.getBackground();
        GridBagConstraints constraints = new GridBagConstraints();
        constraints.fill = GridBagConstraints.BOTH;
        constraints.gridwidth = 3;
        dialogPanel.add(buttonSkip, constraints);
        buttonSkip.addMouseListener((MouseClickListener) _ -> controller.requestSkip());
    }

    /**
     * Updates the meepleButtons to reflect the current placement options.
     */
    private void updatePlacementButtons() {
        MeepleKind kind = PieceChoice.get();
        for (GridDirection direction : GridDirection.values()) {
            TerrainType terrain = tile.getTerrain(direction);
            boolean spot = tile.hasMeepleSpot(direction) && controller.getSettings().getMeepleRule(terrain);
            boolean fits = (spot || kind == MeepleKind.BARN) && currentPlayer.hasMeeple(kind)
                    && tile.allowsPlacingMeeple(direction, currentPlayer, kind, controller.getSettings());
            PlacementButton button = meepleButtons.get(direction);
            button.setCompanionFinder(wanted -> PieceChoice.companionFor(terrain, currentPlayer, wanted));
            if (spot || fits) {
                button.setIcon(getMeepleIcon(terrain));
            } else {
                button.setIcon(getMeepleIcon(TerrainType.OTHER));
            }
            if (fits) {
                button.setEnabled(true);
                button.setBackground(defaultButtonColor);
            } else {
                button.setEnabled(false);
                button.setBackground(SwingColors.light(currentPlayer.getColor()));
            }
        }
    }

    /**
     * Returns the meeple icon for a terrain type, which is loaded only once.
     * @param terrain is the terrain type of the meeple.
     * @return the meeple icon.
     */
    private ImageIcon getMeepleIcon(TerrainType terrain) {
        return meepleIcons.computeIfAbsent(terrain, it -> ImageLoadingUtil.createHighDpiImageIcon(GameSettings.getMeeplePath(it, false)));
    }
}
