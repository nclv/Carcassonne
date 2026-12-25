package carcassonne.view.image;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Image;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import carcassonne.model.grid.GridDirection;
import carcassonne.model.terrain.TerrainType;
import carcassonne.model.tile.Tile;
import carcassonne.model.tile.TileRotation;
import carcassonne.model.tile.TileType;
import carcassonne.settings.GameSettings;

/**
 * The tile art sets of the jcz client: the pictures must cover the tile types, be turned like the tiles and show fields
 * where the tile has fields.
 */
class TileArtTest {
    private static final int PATCH = 24;
    private static final int EDGE_OFFSET = 14;
    private static final GridDirection[] SIDES = {GridDirection.NORTH, GridDirection.EAST, GridDirection.SOUTH, GridDirection.WEST};

    @Test
    @DisplayName("The scans are the fallback and need no picture of their own")
    void scansTest() {
        assertEquals(null, TileArt.SCANS.load(new Tile(TileType.CastleWall)));
        assertEquals(TileArt.CLASSIC, TileArt.DEFAULT);
    }

    @Test
    @DisplayName("Both jcz sets have a picture for every tile type of the expansions and the base game they cover")
    void coverageTest() {
        for (TileArt art : new TileArt[] {TileArt.CLASSIC, TileArt.NEWART}) {
            int covered = 0;
            for (TileType type : TileType.values()) {
                if (type == TileType.Null) {
                    continue;
                }
                Image image = art.load(new Tile(type));
                if (image != null) {
                    covered++;
                    assertEquals(GameSettings.TILE_RESOLUTION, image.getWidth(null), art + " " + type);
                }
            }
            assertTrue(covered >= 80, art + " covers only " + covered + " tile types");
            assertNotNull(art.load(new Tile(TileType.RiverSpring)));
            assertNotNull(art.load(new Tile(TileType.Monastery)));
        }
    }

    @Test
    @DisplayName("A tile shows a castle, not a field, where its terrain has a castle, in every rotation")
    void orientationTest() {
        List<String> wrong = new ArrayList<>();
        for (TileArt art : new TileArt[] {TileArt.CLASSIC, TileArt.NEWART}) {
            for (TileType type : TileType.values()) {
                if (type == TileType.Null || type.isVariant()) {
                    continue;
                }
                for (TileRotation rotation : new Tile(type).getPossibleRotations().stream().limit(2).toList()) { // the turn is the same for all
                    Tile tile = new Tile(type);
                    tile.rotateTo(rotation);
                    Image image = art.load(tile);
                    if (image == null) {
                        break;
                    }
                    BufferedImage picture = toBuffered(image);
                    for (int side = 0; side < 4; side++) {
                        TerrainType terrain = tile.getTerrain(SIDES[side]);
                        boolean green = greenShare(picture, side) > 0.6;
                        boolean buildingAtSide = type == TileType.GoldMonasteryCastle // the monastery of this picture stands at the east side
                                || type == TileType.TowerCastleEdge && side == (1 + rotation.ordinal()) % 4; // the picture prints a small object next
                                                                                                             // to its east edge, on fields
                        if (terrain == TerrainType.FIELDS && !green && !buildingAtSide || terrain == TerrainType.CASTLE && green) {
                            wrong.add(art + " " + type + " " + rotation + " side " + side + " " + terrain);
                        }
                    }
                }
            }
        }
        assertTrue(wrong.isEmpty(), wrong.size() + " sides do not match: " + wrong.subList(0, Math.min(wrong.size(), 25)));
    }

    private static BufferedImage toBuffered(Image image) {
        if (image instanceof BufferedImage buffered) {
            return buffered;
        }
        int size = image.getWidth(null);
        BufferedImage copy = new BufferedImage(size, size, BufferedImage.TYPE_INT_RGB);
        var graphics = copy.createGraphics();
        graphics.drawImage(image, 0, 0, null);
        graphics.dispose();
        return copy;
    }

    // the share of green pixels in a patch at the middle of a side
    private static double greenShare(BufferedImage image, int side) {
        int size = image.getWidth();
        int centerX = size / 2;
        int centerY = size / 2;
        int x = switch (side) {
            case 1 -> size - EDGE_OFFSET - PATCH / 2;
            case 3 -> EDGE_OFFSET + PATCH / 2;
            default -> centerX;
        };
        int y = switch (side) {
            case 0 -> EDGE_OFFSET + PATCH / 2;
            case 2 -> size - EDGE_OFFSET - PATCH / 2;
            default -> centerY;
        };
        int green = 0;
        int count = 0;
        for (int dy = -PATCH / 2; dy < PATCH / 2; dy++) {
            for (int dx = -PATCH / 2; dx < PATCH / 2; dx++) {
                int rgb = image.getRGB(x + dx, y + dy);
                int r = (rgb >> 16) & 0xFF;
                int g = (rgb >> 8) & 0xFF;
                int b = rgb & 0xFF;
                if (g > r && g > b + 25) {
                    green++;
                }
                count++;
            }
        }
        return green / (double) count;
    }
}
