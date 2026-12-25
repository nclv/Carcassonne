package carcassonne.view.image;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Rectangle2D;

/**
 * Draws the tower of The Tower on its foundation: a stack of stone floors with battlements, one band for each floor,
 * and a marker in the color of the player whose meeple closes it.
 */
public final class TowerIcon {
    private static final Color STONE_LIGHT = new Color(206, 198, 184);
    private static final Color STONE_DARK = new Color(128, 118, 104);
    private static final Color OUTLINE = new Color(60, 52, 44);
    private static final int MINIMAL_WIDTH = 10;
    private static final double WIDTH_SHARE = 0.15; // share of the tile size
    private static final double FLOOR_SHARE = 0.55; // share of the tower width
    private static final double MAXIMAL_HEIGHT_SHARE = 0.4; // of the tile size
    private static final int BATTLEMENTS = 3;

    private TowerIcon() {
        // private constructor ensures non-instantiability!
    }

    /**
     * Paints a tower over a tile.
     * @param graphics is the graphics of the tile, whose origin is the upper left corner of the tile.
     * @param tileSize is the size of the tile in pixels.
     * @param centerX is the place of the foundation as a share of the tile width.
     * @param centerY is the place of the foundation as a share of the tile height.
     * @param floors is the number of floors, nothing is painted for 0.
     * @param closedBy is the color of the player whose meeple stands on the tower, or null for an open tower.
     * @param large tells whether the meeple on the tower is a large one, which is drawn bigger.
     */
    public static void paint(Graphics2D graphics, int tileSize, double centerX, double centerY, int floors, Color closedBy, boolean large) {
        if (floors <= 0) {
            return;
        }
        int width = Math.max(MINIMAL_WIDTH, (int) (tileSize * WIDTH_SHARE));
        double floorHeight = Math.min(width * FLOOR_SHARE, tileSize * MAXIMAL_HEIGHT_SHARE / floors);
        double height = floorHeight * floors;
        float stroke = Math.max(1f, width / 12f);
        double left = centerX * tileSize - width / 2.0;
        double battlement = width / (2.0 * BATTLEMENTS - 1);
        double diameter = width * (large ? 1.1 : 0.8);
        double above = battlement + (closedBy != null ? diameter * 0.9 : 0) + stroke; // what stands over the top floor
        double bottom = Math.min(Math.max(centerY * tileSize + height / 2, height + above + 1), tileSize - 1 - stroke); // the tower stays on its tile
        double top = bottom - height;
        graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        for (int index = 0; index < BATTLEMENTS; index++) {
            graphics.setColor(STONE_DARK);
            Rectangle2D block = new Rectangle2D.Double(left + 2 * index * battlement, top - battlement, battlement, battlement);
            graphics.fill(block);
            graphics.setColor(OUTLINE);
            graphics.setStroke(new BasicStroke(stroke));
            graphics.draw(block);
        }
        for (int floor = 0; floor < floors; floor++) {
            double floorTop = top + floor * floorHeight;
            Rectangle2D band = new Rectangle2D.Double(left, floorTop, width, floorHeight);
            graphics.setPaint(new GradientPaint((float) left, (float) floorTop, STONE_LIGHT, (float) (left + width), (float) floorTop, STONE_DARK));
            graphics.fill(band);
            graphics.setColor(OUTLINE);
            graphics.setStroke(new BasicStroke(stroke));
            graphics.draw(band);
        }
        if (closedBy != null) {
            Ellipse2D marker = new Ellipse2D.Double(left + (width - diameter) / 2, top - battlement - diameter * 0.9, diameter, diameter);
            graphics.setColor(closedBy);
            graphics.fill(marker);
            graphics.setColor(OUTLINE);
            graphics.setStroke(new BasicStroke(stroke));
            graphics.draw(marker);
        }
        if (floors > 1) {
            paintCount(graphics, String.valueOf(floors), (int) (left + width + width / 6.0), (int) bottom, width, tileSize);
        }
    }

    // the number is white with a dark outline, so it can be read on any tile, and it stays on the tile
    private static void paintCount(Graphics2D graphics, String text, int right, int baseline, int width, int tileSize) {
        graphics.setFont(graphics.getFont().deriveFont(Font.BOLD, Math.max(10f, width * 0.9f)));
        FontMetrics metrics = graphics.getFontMetrics();
        int x = Math.max(2, Math.min(right, tileSize - metrics.stringWidth(text) - 2));
        int y = Math.max(metrics.getAscent() + 2, Math.min(baseline, tileSize - metrics.getDescent() - 2));
        graphics.setColor(OUTLINE);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                graphics.drawString(text, x + dx, y + dy);
            }
        }
        graphics.setColor(Color.WHITE);
        graphics.drawString(text, x, y);
    }
}
