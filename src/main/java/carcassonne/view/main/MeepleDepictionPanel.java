package carcassonne.view.main;

import java.awt.Color;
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
import carcassonne.view.image.TowerIcon;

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
    private int floors;
    private double towerX;
    private double towerY;
    private Color towerColor;
    private boolean towerLarge;

    /**
     * Creates the meeple panel.
     * @param scalingFactor is the initial scaling factor.
     * @param controller is the responsible {@link MainController}.
     */
    public MeepleDepictionPanel(int scalingFactor, ControllerFacade controller) {
        this(scalingFactor, controller, 0, 0);
    }

    /**
     * Creates the meeple panel of the tile at a position of the grid.
     * @param scalingFactor is the initial scaling factor.
     * @param controller is the responsible {@link MainController}.
     * @param x is the x coordinate of the tile on the grid.
     * @param y is the y coordinate of the tile on the grid.
     */
    public MeepleDepictionPanel(int scalingFactor, ControllerFacade controller, int x, int y) {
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
            MeepleDepiction meepleLabel = new MeepleDepiction(scalingFactor, controller, direction, x, y);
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
        setTower(0, 0, 0, null, false);
    }

    /**
     * Resets the meeples and the placement preview in this panel. The gold ingots and the tower of the tile stay.
     */
    public void resetMeeples() {
        labels.values().forEach(MeepleDepiction::reset);
    }

    /**
     * Sets the tower that is drawn over the tile.
     * @param floorCount is the number of floors, 0 for no tower.
     * @param x is the place of the foundation as a share of the tile width.
     * @param y is the place of the foundation as a share of the tile height.
     * @param closedBy is the color of the player whose meeple stands on the tower, or null for an open tower.
     * @param large tells whether the meeple on the tower is a large one.
     */
    public void setTower(int floorCount, double x, double y, Color closedBy, boolean large) {
        floors = floorCount;
        towerX = x;
        towerY = y;
        towerColor = closedBy;
        towerLarge = large;
        repaint();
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
            TowerIcon.paint(copy, size.width, towerX, towerY, floors, towerColor, towerLarge);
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
