package carcassonne.view.image;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import carcassonne.model.tile.TileMark;
import carcassonne.model.tile.TileRotation;
import carcassonne.model.tile.TileType;
import carcassonne.model.tile.TowerFoundation;
import carcassonne.view.main.MeepleDepictionPanel;

/**
 * The towers that stand on the tiles of The Tower.
 */
class TowerIconTest {
    private static final int TILE = 200;
    private static final int MARGIN = 20;
    private static final Color RED = new Color(250, 0, 0);

    // paints on an image with a margin around the tile, so that paint outside of the tile can be found
    private static BufferedImage paint(int tileSize, double x, double y, int floors, Color closedBy, boolean large) {
        BufferedImage image = new BufferedImage(tileSize + 2 * MARGIN, tileSize + 2 * MARGIN, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = image.createGraphics();
        graphics.translate(MARGIN, MARGIN);
        TowerIcon.paint(graphics, tileSize, x, y, floors, closedBy, large);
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

    private static boolean has(BufferedImage image, Color color) {
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                if (image.getRGB(x, y) == color.getRGB()) {
                    return true;
                }
            }
        }
        return false;
    }

    @Test
    @DisplayName("A foundation without floors stays as it is")
    void emptyTest() {
        assertEquals(0, painted(paint(TILE, 0.5, 0.5, 0, null, false)));
    }

    @Test
    @DisplayName("More floors make a taller tower, and the tower never leaves its tile, for any foundation, size and number of floors")
    void insideTest() {
        for (TileType type : TileType.validTiles()) {
            if (!type.hasMark(TileMark.TOWER)) {
                continue;
            }
            for (TileRotation rotation : new TileRotation[] {TileRotation.UP, TileRotation.TILTED_RIGHT}) {
                TowerFoundation.Share place = TowerFoundation.of(type, rotation);
                for (int size : new int[] {40, 100, TILE, 400}) {
                    for (int floors : new int[] {1, 5, 20}) {
                        for (Color closedBy : new Color[] {null, RED}) {
                            BufferedImage image = paint(size, place.x(), place.y(), floors, closedBy, closedBy != null);
                            assertTrue(painted(image) > 0, type + " " + size + " " + floors);
                            for (int y = 0; y < image.getHeight(); y++) {
                                for (int x = 0; x < image.getWidth(); x++) {
                                    boolean outside = x < MARGIN || y < MARGIN || x >= MARGIN + size || y >= MARGIN + size;
                                    assertFalse(outside && (image.getRGB(x, y) >>> 24) > 0, "paint outside of the tile at " + (x - MARGIN) + ","
                                            + (y - MARGIN) + " " + type + " " + rotation + " size " + size + " floors " + floors);
                                }
                            }
                        }
                    }
                }
            }
        }
        assertTrue(painted(paint(TILE, 0.5, 0.5, 3, null, false)) > painted(paint(TILE, 0.5, 0.5, 1, null, false)));
    }

    @Test
    @DisplayName("A meeple on the tower shows in the color of its owner, and an open tower has no such mark")
    void closedTest() {
        assertFalse(has(paint(TILE, 0.5, 0.5, 2, null, false), RED));
        assertTrue(has(paint(TILE, 0.5, 0.5, 2, RED, false), RED));
        assertTrue(painted(paint(TILE, 0.5, 0.5, 2, RED, true)) > painted(paint(TILE, 0.5, 0.5, 2, RED, false)), "The large meeple is bigger");
    }

    @Test
    @DisplayName("The panel shows the tower it was given, keeps it when the meeples go and loses it with the round")
    void panelTest() {
        MeepleDepictionPanel panel = new MeepleDepictionPanel(TILE, null);
        panel.setBounds(0, 0, TILE, TILE);
        panel.setGold(1);
        panel.setTower(3, 0.5, 0.5, RED, false);
        assertTrue(has(render(panel), RED));

        panel.resetMeeples();
        BufferedImage kept = render(panel);
        assertTrue(has(kept, RED), "The tower stays when a meeple leaves the tile");
        assertTrue(painted(kept) > painted(paintGoldOnly()), "The gold stays too");

        panel.resetAll();
        assertEquals(0, painted(render(panel)));
    }

    private static BufferedImage paintGoldOnly() {
        BufferedImage image = new BufferedImage(TILE, TILE, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = image.createGraphics();
        GoldIcon.paint(graphics, TILE, 1);
        graphics.dispose();
        return image;
    }

    private static BufferedImage render(MeepleDepictionPanel panel) {
        BufferedImage image = new BufferedImage(TILE, TILE, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = image.createGraphics();
        panel.paint(graphics);
        graphics.dispose();
        return image;
    }
}
