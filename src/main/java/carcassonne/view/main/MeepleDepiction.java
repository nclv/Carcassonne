package carcassonne.view.main;

import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;

import javax.swing.Icon;
import javax.swing.JLabel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;

import carcassonne.control.ControllerFacade;
import carcassonne.control.MainController;
import carcassonne.model.MeepleKind;
import carcassonne.model.Player;
import carcassonne.model.grid.GridDirection;
import carcassonne.model.terrain.TerrainType;
import carcassonne.util.Messages;
import carcassonne.view.PaintShop;
import carcassonne.view.image.PieceIcons;
import carcassonne.view.secondary.PlacementButtonMouseAdapter;
import carcassonne.view.util.PieceChoice;
import carcassonne.view.util.SwingColors;
import carcassonne.view.util.TowerChoice;

/**
 * Special {@link JLabel} for showing meeples.
 * @author Timur Saglam
 */
public class MeepleDepiction {
    private static final int MEEPLE_SCALING_THRESHOLD = 100;
    private static final int INITIAL_MEEPLE_SIZE = 25;
    private static final int LARGE_FACTOR_PERCENT = 150;
    private static final int COMPANION_PERCENT = 75;
    private static final int PAIRED_PERCENT = 85;
    private static final int GAP = 1;
    private static final String LARGE_HINT = Messages.get("meeple.largeHint");
    private static final String MAYOR_HINT = Messages.get("meeple.mayorHint");
    private static final String BARN_HINT = Messages.get("meeple.barnHint");
    private static final String WAGON_HINT = Messages.get("meeple.wagonHint");
    private final GridDirection direction;
    private MeepleKind kind = MeepleKind.STANDARD;
    private MeepleKind companion;
    private Player player;
    private final MouseAdapter mouseAdapter;
    private TerrainType terrain;
    private final JLabel label;
    private boolean preview;
    private int meepleSize;

    /**
     * Creates a blank meeple label.
     * @param controller is the {@link MainController} of the game.
     * @param direction is the {@link GridDirection} where the meeple label sits on the tile.
     */
    public MeepleDepiction(int scalingFactor, ControllerFacade controller, GridDirection direction) {
        this(scalingFactor, controller, direction, 0, 0);
    }

    /**
     * Creates a blank meeple label on the tile at a position of the grid, whose clicks build a tower floor or put a meeple
     * on the tower of that tile while the player chose such an action.
     * @param scalingFactor is the initial scaling factor.
     * @param controller is the {@link MainController} of the game.
     * @param direction is the {@link GridDirection} where the meeple label sits on the tile.
     * @param x is the x coordinate of the tile on the grid.
     * @param y is the y coordinate of the tile on the grid.
     */
    public MeepleDepiction(int scalingFactor, ControllerFacade controller, GridDirection direction, int x, int y) {
        this.direction = direction;
        updateMeepleSize(scalingFactor);
        terrain = TerrainType.OTHER;
        label = new JLabel(PaintShop.getPreviewMeeple(terrain, meepleSize));
        label.setHorizontalAlignment(SwingConstants.CENTER);
        preview = false;
        mouseAdapter = new MouseAdapter() {
            // Reacts on release, because Swing drops the click when the mouse moves between press and release.
            @Override
            public void mouseReleased(MouseEvent event) {
                if (SwingUtilities.isLeftMouseButton(event) && label.contains(event.getPoint())) {
                    TowerChoice.Action action = TowerChoice.get();
                    if (action != TowerChoice.Action.NONE) {
                        TowerChoice.set(TowerChoice.Action.NONE); // a tower action is one click
                        controller.requestTowerAction(x, y, action == TowerChoice.Action.MEEPLE);
                        return;
                    }
                    MeepleKind clicked = PlacementButtonMouseAdapter.kindOf(event);
                    controller.requestMeeplePlacement(direction, clicked, PieceChoice.companionFor(terrain, player, clicked));
                }
            }

            @Override
            public void mouseEntered(MouseEvent event) {
                setMeepleIcon();
            }

            @Override
            public void mouseExited(MouseEvent event) {
                setPreviewIcon();
            }
        };
    }

    /**
     * Refreshes its icon by getting the newest image from the {@link PaintShop}.
     */
    public void refresh() {
        if (terrain != TerrainType.OTHER && !preview) {
            setMeepleIcon();
        }
    }

    /**
     * Resets the label, which means it displays nothing.
     */
    public void reset() {
        terrain = TerrainType.OTHER;
        setPreviewIcon();
        label.removeMouseListener(mouseAdapter);
    }

    /**
     * Sets the icon of the meeple label according to the {@link Player} and terrain type.
     * @param terrain is the terrain type and affects the meeple type.
     * @param player is the {@link Player}, which affects the color.
     * @param kind is the kind of the meeple. The large meeple is drawn bigger, the mayor, the wagon and the barn have icons
     * of their own.
     */
    public void setIcon(TerrainType terrain, Player player, MeepleKind kind) {
        setIcon(terrain, player, kind, null);
    }

    /**
     * Sets the icon of the meeple label according to the {@link Player} and terrain type, with a builder or pig next to it.
     * @param terrain is the terrain type and affects the meeple type.
     * @param player is the {@link Player}, which affects the color.
     * @param kind is the kind of the meeple.
     * @param companion is the builder or pig drawn next to the meeple, or null for none.
     */
    public void setIcon(TerrainType terrain, Player player, MeepleKind kind, MeepleKind companion) {
        this.terrain = terrain;
        this.player = player;
        this.kind = kind;
        this.companion = companion;
        preview = false;
        label.setToolTipText(null);
        refresh();
    }

    /**
     * Sets the specific {@link TerrainType} as meeple placement preview, which means a transparent image of the correlating
     * meeple.
     * @param terrain is the specific {@link TerrainType}.
     * @param player is the {@link Player} who is currently active.
     */
    public void setPreview(TerrainType terrain, Player player) {
        this.terrain = terrain;
        this.player = player;
        kind = MeepleKind.STANDARD;
        companion = null;
        preview = true;
        label.setToolTipText(hintFor(terrain, direction, player));
        label.addMouseListener(mouseAdapter);
        setPreviewIcon();
    }

    /**
     * Grants access to the {@link JLabel} itself.
     * @return the {@link JLabel}
     */
    public JLabel getLabel() {
        return label;
    }

    /**
     * Specifies the size of the meeple and therefore the meeple label.
     * @param scalingFactor the new size in percent. Might be limited by the MEEPLE_SCALING_THRESHOLD. Set to 100 for the
     * original size.
     */
    public void setMeepleSize(int scalingFactor) {
        updateMeepleSize(scalingFactor);
        if (terrain == TerrainType.OTHER || preview) {
            setPreviewIcon();
        } else {
            setMeepleIcon();
        }
    }

    // calculates the meeple size from the scaling factor, which also represents the tile size.
    private void updateMeepleSize(int scalingFactor) {
        int limitedFactor = Math.min(scalingFactor, MEEPLE_SCALING_THRESHOLD);
        meepleSize = INITIAL_MEEPLE_SIZE * limitedFactor / 100;
    }

    private void setMeepleIcon() {
        Color color = SwingColors.of(player.getColor());
        boolean paired = companion != null && PieceIcons.hasIcon(companion);
        int size = paired ? meepleSize * PAIRED_PERCENT / 100 : meepleSize; // the pair must fit the cell of the tile
        Icon icon;
        if (PieceIcons.hasIcon(kind)) {
            icon = PieceIcons.scalable(kind, color, size * LARGE_FACTOR_PERCENT / 100);
        } else {
            icon = PaintShop.getColoredMeeple(terrain, player, size);
        }
        if (paired) {
            icon = new PairIcon(icon, PieceIcons.scalable(companion, color, Math.max(size * COMPANION_PERCENT / 100, 1)));
        }
        label.setIcon(icon);
    }

    // the meeple and next to it the builder or pig, which never cover each other
    private record PairIcon(Icon meeple, Icon companion) implements Icon {
        @Override
        public void paintIcon(Component component, Graphics graphics, int x, int y) {
            meeple.paintIcon(component, graphics, x, y + (getIconHeight() - meeple.getIconHeight()) / 2);
            companion.paintIcon(component, graphics, x + meeple.getIconWidth() + GAP, y + getIconHeight() - companion.getIconHeight());
        }

        @Override
        public int getIconWidth() {
            return meeple.getIconWidth() + GAP + companion.getIconWidth();
        }

        @Override
        public int getIconHeight() {
            return Math.max(meeple.getIconHeight(), companion.getIconHeight());
        }
    }

    private void setPreviewIcon() { // empty icon TileTerrain.OTHER
        label.setIcon(PaintShop.getPreviewMeeple(terrain, meepleSize));
    }

    private static String hintFor(TerrainType terrain, GridDirection position, Player player) {
        List<String> hints = new ArrayList<>();
        if (player.hasMeeple(MeepleKind.LARGE)) {
            hints.add(LARGE_HINT);
        }
        if (terrain == TerrainType.CASTLE && player.hasMeeple(MeepleKind.MAYOR)) {
            hints.add(MAYOR_HINT);
        }
        if (terrain == TerrainType.FIELDS && GridDirection.indirectNeighbors().contains(position) && player.hasMeeple(MeepleKind.BARN)) {
            hints.add(BARN_HINT);
        }
        if (terrain != TerrainType.FIELDS && player.hasSpecialMeeple(MeepleKind.WAGON)) {
            hints.add(WAGON_HINT);
        }
        return hints.isEmpty() ? null : String.join(" ", hints);
    }
}
