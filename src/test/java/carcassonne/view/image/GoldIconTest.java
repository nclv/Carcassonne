package carcassonne.view.image;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import carcassonne.view.main.MeepleDepictionPanel;

/**
 * The gold ingots that lie on a tile.
 */
class GoldIconTest {
    private static final int TILE = 200;

    private static BufferedImage paint(int tileSize, int ingots) {
        BufferedImage image = new BufferedImage(tileSize, tileSize, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = image.createGraphics();
        GoldIcon.paint(graphics, tileSize, ingots);
        graphics.dispose();
        return image;
    }

    private static int painted(BufferedImage image) {
        int count = 0;
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                count += (image.getRGB(x, y) >>> 24) > 0 ? 1 : 0;
            }
        }
        return count;
    }

    private static boolean hasGold(BufferedImage image) {
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                int rgb = image.getRGB(x, y);
                if ((rgb >>> 24) == 255 && ((rgb >> 16) & 0xFF) >= 190 && ((rgb >> 8) & 0xFF) >= 130 && (rgb & 0xFF) <= 100) {
                    return true;
                }
            }
        }
        return false;
    }

    @Test
    @DisplayName("A tile without ingots stays as it is")
    void emptyTest() {
        assertEquals(0, painted(paint(TILE, 0)));
    }

    @Test
    @DisplayName("An ingot is gold and sits in the upper left corner of the tile, in every tile size")
    void cornerTest() {
        for (int size : new int[] {30, 60, 100, TILE, 400}) {
            BufferedImage image = paint(size, 1);
            assertTrue(painted(image) > 0, "size " + size);
            assertTrue(hasGold(image), "gold colour at size " + size);
            for (int y = 0; y < size; y++) {
                for (int x = 0; x < size; x++) {
                    if ((image.getRGB(x, y) >>> 24) > 0) {
                        assertTrue(x < size / 2 && y < size / 2, "painted outside the corner at " + x + "," + y + " size " + size);
                    }
                }
            }
        }
    }

    @Test
    @DisplayName("Several ingots add their number next to the ingot")
    void countTest() {
        int one = painted(paint(TILE, 1));
        assertTrue(painted(paint(TILE, 2)) > one);
        assertTrue(painted(paint(TILE, 10)) > painted(paint(TILE, 2)), "Two digits need more room than one");
    }

    @Test
    @DisplayName("The panel over a tile shows the ingots it was given and nothing once they are taken")
    void panelTest() {
        MeepleDepictionPanel panel = new MeepleDepictionPanel(TILE, null);
        panel.setBounds(0, 0, TILE, TILE);
        panel.setGold(2);
        BufferedImage image = new BufferedImage(TILE, TILE, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = image.createGraphics();
        panel.paint(graphics);
        graphics.dispose();
        assertTrue(hasGold(image));

        panel.setGold(0);
        image = new BufferedImage(TILE, TILE, BufferedImage.TYPE_INT_ARGB);
        graphics = image.createGraphics();
        panel.paint(graphics);
        graphics.dispose();
        assertTrue(!hasGold(image));
    }

    @Test
    @DisplayName("The ingots stay on the tile when its meeples or its meeple preview are reset, and go with the round")
    void resetMeeplesTest() {
        MeepleDepictionPanel panel = new MeepleDepictionPanel(TILE, null);
        panel.setBounds(0, 0, TILE, TILE);
        panel.setGold(1);
        panel.resetMeeples();
        BufferedImage image = new BufferedImage(TILE, TILE, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = image.createGraphics();
        panel.paint(graphics);
        graphics.dispose();
        assertTrue(hasGold(image));

        panel.resetAll();
        image = new BufferedImage(TILE, TILE, BufferedImage.TYPE_INT_ARGB);
        graphics = image.createGraphics();
        panel.paint(graphics);
        graphics.dispose();
        assertTrue(!hasGold(image));
    }
}
