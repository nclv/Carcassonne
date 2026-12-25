package carcassonne.view.main;

import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.util.EnumMap;
import java.util.Map;

import javax.swing.JPanel;

import carcassonne.control.ControllerFacade;
import carcassonne.control.MainController;
import carcassonne.model.MeepleKind;
import carcassonne.model.Player;
import carcassonne.model.grid.GridDirection;
import carcassonne.model.terrain.TerrainType;
import carcassonne.model.tile.Tile;
import carcassonne.view.image.GoldIcon;

/**
 * {@link JPanel} encapsulates the nine {@link MeepleDepiction}s of a specific {@link Tile}.
 * @author Timur Saglam
 */
public class MeepleDepictionPanel extends JPanel {

    private static final int GRID_INDEX_OFFSET = 1;
    private static final long serialVersionUID = -1475325065701922699L;
    private final ControllerFacade controller;
    private final Map<GridDirection, MeepleDepiction> labels;
    private Dimension size;
    private int gold;

    /**
     * Creates the meeple panel.
     * @param scalingFactor is the initial scaling factor.
     * @param controller is the responsible {@link MainController}.
     */
    public MeepleDepictionPanel(int scalingFactor, ControllerFacade controller) {
        this.controller = controller;
        labels = new EnumMap<>(GridDirection.class);
        setOpaque(false);
        setLayout(new GridBagLayout());
        size = new Dimension(scalingFactor, scalingFactor);
        GridBagConstraints constraints = new GridBagConstraints();
        constraints.weightx = 1; // evenly distributes meeple grid
        constraints.weighty = 1;
        constraints.fill = GridBagConstraints.BOTH;
        for (GridDirection direction : GridDirection.values()) {
            MeepleDepiction meepleLabel = new MeepleDepiction(scalingFactor, controller, direction);
            constraints.gridx = direction.getX() + GRID_INDEX_OFFSET;
            constraints.gridy = direction.getY() + GRID_INDEX_OFFSET;
            labels.put(direction, meepleLabel);
            add(meepleLabel.getLabel(), constraints);
        }
    }

    /**
     * Places a meeple in a specific position on this panel.
     * @param terrain specifies the meeple type.
     * @param position is the specific position where the meeple is placed, correlating to the position on the tile.
     * @param owner is the player that owns the meeple.
     * @param kind is the kind of the meeple.
     * @param companion is the builder or pig next to the meeple, or null.
     */
    public void placeMeeple(TerrainType terrain, GridDirection position, Player owner, MeepleKind kind, MeepleKind companion) {
        labels.get(position).setIcon(terrain, owner, kind, companion);
    }

    /**
     * Enables the meeple preview on one all meeples of a specific {@link Tile}.
     * @param tile is the specific {@link Tile}.
     * @param currentPlayer determines the color of the preview.
     */
    public void setMeeplePreview(Tile tile, Player currentPlayer) {
        for (GridDirection direction : GridDirection.values()) {
            TerrainType terrain = tile.getTerrain(direction);
            if (tile.hasMeepleSpot(direction) && tile.allowsPlacingAnyMeeple(direction, currentPlayer, controller.getSettings())
                    && controller.getSettings().getMeepleRule(terrain)) {
                labels.get(direction).setPreview(tile.getTerrain(direction), currentPlayer);
            }
        }
    }

    /**
     * Updates the size of the panel with a scaling factor.
     * @param scalingFactor is the scaling factor in pixels.
     */
    public void setSize(int scalingFactor) {
        size = new Dimension(scalingFactor, scalingFactor);
        labels.values().forEach(it -> it.setMeepleSize(scalingFactor));
    }

    /**
     * Refreshes all meeple labels in this panel. This updates the images to color changes.
     */
    public void refreshAll() {
        labels.values().forEach(MeepleDepiction::refresh);
    }

    /**
     * Resets all meeples in this panel.
     */
    public void resetAll() {
        resetMeeples();
        setGold(0);
    }

    /**
     * Resets the meeples and the placement preview in this panel. The gold ingots of the tile stay.
     */
    public void resetMeeples() {
        labels.values().forEach(MeepleDepiction::reset);
    }

    /**
     * Sets the number of gold ingots that are drawn over the tile.
     * @param ingots is the number of ingots.
     */
    public void setGold(int ingots) {
        gold = ingots;
        repaint();
    }

    @Override
    public void paint(Graphics graphics) {
        super.paint(graphics);
        Graphics2D copy = (Graphics2D) graphics.create();
        try {
            GoldIcon.paint(copy, size.width, gold);
        } finally {
            copy.dispose();
        }
    }

    @Override
    public Dimension getPreferredSize() {
        return size;
    }

    @Override
    public Dimension getMaximumSize() {
        return size;
    }
}
