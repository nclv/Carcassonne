package carcassonne.view.main;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

import javax.swing.ImageIcon;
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

/**
 * Special {@link JLabel} for showing meeples.
 * @author Timur Saglam
 */
public class MeepleDepiction {
    private static final int MEEPLE_SCALING_THRESHOLD = 100;
    private static final int INITIAL_MEEPLE_SIZE = 25;
    private static final int LARGE_FACTOR_PERCENT = 150;
    private static final int COMPANION_PERCENT = 80;
    private static final Color HALO = new Color(255, 255, 255, 215);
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
        this.direction = direction;
        updateMeepleSize(scalingFactor);
        terrain = TerrainType.OTHER;
        label = new JLabel(PaintShop.getPreviewMeeple(terrain, meepleSize));
        label.setHorizontalAlignment(SwingConstants.CENTER);
        preview = false;
        mouseAdapter = new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent event) {
                if (SwingUtilities.isLeftMouseButton(event)) {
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
        ImageIcon icon;
        if (PieceIcons.hasIcon(kind)) {
            icon = PieceIcons.get(kind, SwingColors.of(player.getColor()), meepleSize * LARGE_FACTOR_PERCENT / 100);
        } else {
            icon = PaintShop.getColoredMeeple(terrain, player, meepleSize);
        }
        if (companion != null && PieceIcons.hasIcon(companion)) {
            icon = withCompanion(icon,
                    PieceIcons.get(companion, SwingColors.of(player.getColor()), Math.max(icon.getIconWidth() * COMPANION_PERCENT / 100, 1)));
        }
        label.setIcon(icon);
    }

    // draws the builder or pig into the lower right corner of the meeple icon
    private static ImageIcon withCompanion(ImageIcon meeple, ImageIcon companion) {
        int width = Math.max(meeple.getIconWidth(), 1);
        int height = Math.max(meeple.getIconHeight(), 1);
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = image.createGraphics();
        graphics.drawImage(meeple.getImage(), 0, 0, width, height, null);
        int x = width - companion.getIconWidth();
        int y = height - companion.getIconHeight();
        graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        graphics.setColor(HALO);
        graphics.fillOval(x - 1, y - 1, companion.getIconWidth() + 2, companion.getIconHeight() + 2);
        graphics.drawImage(companion.getImage(), x, y, null);
        graphics.dispose();
        return new ImageIcon(image);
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
