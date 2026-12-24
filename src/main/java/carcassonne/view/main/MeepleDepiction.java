package carcassonne.view.main;

import java.awt.Color;
import java.awt.Font;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;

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
import carcassonne.view.secondary.PlacementButtonMouseAdapter;

/**
 * Special {@link JLabel} for showing meeples.
 * @author Timur Saglam
 */
public class MeepleDepiction {
    private static final int MEEPLE_SCALING_THRESHOLD = 100;
    private static final int INITIAL_MEEPLE_SIZE = 25;
    private static final int LARGE_FACTOR_PERCENT = 150;
    private static final String LARGE_HINT = Messages.get("meeple.largeHint");
    private static final String MAYOR_HINT = Messages.get("meeple.mayorHint");
    private static final String MAYOR_LETTER = Messages.get("meeple.mayorLetter");
    private static final String BARN_HINT = Messages.get("meeple.barnHint");
    private static final String BARN_LETTER = Messages.get("meeple.barnLetter");
    private static final String WAGON_HINT = Messages.get("meeple.wagonHint");
    private static final String WAGON_LETTER = Messages.get("meeple.wagonLetter");
    private final GridDirection direction;
    private MeepleKind kind = MeepleKind.STANDARD;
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
                    controller.requestMeeplePlacement(direction, PlacementButtonMouseAdapter.kindOf(event));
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
     * @param kind is the kind of the meeple. The large meeple is drawn bigger, the mayor is marked with a letter.
     */
    public void setIcon(TerrainType terrain, Player player, MeepleKind kind) {
        this.terrain = terrain;
        this.player = player;
        this.kind = kind;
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
        boolean large = kind == MeepleKind.LARGE || kind == MeepleKind.MAYOR || kind == MeepleKind.BARN || kind == MeepleKind.WAGON;
        label.setIcon(PaintShop.getColoredMeeple(terrain, player, large ? meepleSize * LARGE_FACTOR_PERCENT / 100 : meepleSize));
        markKind(kind);
    }

    private void setPreviewIcon() { // empty icon TileTerrain.OTHER
        label.setIcon(PaintShop.getPreviewMeeple(terrain, meepleSize));
        markKind(MeepleKind.STANDARD);
    }

    // the mayor and the barn are big meeples with a white letter on them
    private void markKind(MeepleKind markedKind) {
        String letter = switch (markedKind) {
            case MAYOR -> MAYOR_LETTER;
            case BARN -> BARN_LETTER;
            case WAGON -> WAGON_LETTER;
            default -> null;
        };
        label.setText(letter);
        label.setHorizontalTextPosition(SwingConstants.CENTER);
        label.setVerticalTextPosition(SwingConstants.CENTER);
        label.setForeground(Color.WHITE);
        label.setFont(label.getFont().deriveFont(Font.BOLD));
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
