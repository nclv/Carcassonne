package carcassonne.view.image;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Path2D;

/**
 * Draws the gold ingots of The Gold Mines on a tile: one ingot in the upper left corner and, if there are several,
 * their number next to it.
 */
public final class GoldIcon {
    private static final Color LIGHT = new Color(255, 223, 70);
    private static final Color DARK = new Color(196, 140, 12);
    private static final Color OUTLINE = new Color(110, 72, 0);
    private static final Color SHINE = new Color(255, 255, 255, 170);
    private static final int MINIMAL_WIDTH = 10;
    private static final double WIDTH_SHARE = 0.2; // share of the tile size
    private static final double HEIGHT_SHARE = 0.62; // share of the ingot width
    private static final double MARGIN_SHARE = 0.05;
    private static final double TOP_INSET = 0.2; // the top edge of the ingot is narrower than its bottom edge

    private GoldIcon() {
        // private constructor ensures non-instantiability!
    }

    /**
     * Paints the ingots over a tile.
     * @param graphics is the graphics of the tile, whose origin is the upper left corner of the tile.
     * @param tileSize is the size of the tile in pixels.
     * @param ingots is the number of ingots on the tile, nothing is painted for 0.
     */
    public static void paint(Graphics2D graphics, int tileSize, int ingots) {
        if (ingots <= 0) {
            return;
        }
        int width = Math.max(MINIMAL_WIDTH, (int) (tileSize * WIDTH_SHARE));
        int height = (int) Math.round(width * HEIGHT_SHARE);
        int left = (int) Math.round(tileSize * MARGIN_SHARE);
        int top = left;
        graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        Path2D shape = new Path2D.Double();
        shape.moveTo(left + width * TOP_INSET, top);
        shape.lineTo(left + width * (1 - TOP_INSET), top);
        shape.lineTo(left + width, top + height);
        shape.lineTo(left, top + height);
        shape.closePath();
        graphics.setPaint(new GradientPaint(left, top, LIGHT, left, top + height, DARK));
        graphics.fill(shape);
        graphics.setColor(SHINE);
        graphics.setStroke(new BasicStroke(Math.max(1f, width / 10f)));
        graphics.drawLine(left + (int) (width * 0.3), top + height / 4, left + (int) (width * 0.62), top + height / 4);
        graphics.setColor(OUTLINE);
        graphics.setStroke(new BasicStroke(Math.max(1f, width / 12f)));
        graphics.draw(shape);
        if (ingots > 1) {
            paintCount(graphics, String.valueOf(ingots), left + width + width / 6, top + height, height);
        }
    }

    // the number is white with a dark outline, so it can be read on any tile
    private static void paintCount(Graphics2D graphics, String text, int x, int baseline, int height) {
        graphics.setFont(graphics.getFont().deriveFont(Font.BOLD, Math.max(10f, height * 1.5f)));
        graphics.setColor(OUTLINE);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                graphics.drawString(text, x + dx, baseline + dy);
            }
        }
        graphics.setColor(Color.WHITE);
        graphics.drawString(text, x, baseline);
    }
}
