package carcassonne.view.image;

import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.prefs.Preferences;

import javax.imageio.ImageIO;

import carcassonne.model.tile.Tile;
import carcassonne.model.tile.TileMark;
import carcassonne.settings.GameSettings;
import carcassonne.view.PaintShop;

/**
 * The artwork of the tiles. The scans are the tiles of the game as they are, the other two sets are pictures of the jcz
 * client: one image per tile type, turned to the rotation of the tile when it is needed. A tile type that a set has no
 * picture for is shown with the scan. The choice is stored in the user preferences.
 */
public enum TileArt {
    /** The scans of the tiles of the game, with one file per rotation. */
    SCANS("tiles/", "tileArt.scans"),
    /** The classic art of the jcz client. */
    CLASSIC("tiles-classic/", "tileArt.classic"),
    /** The new art of the jcz client. */
    NEWART("tiles-newart/", "tileArt.newart");

    /** The art that is used until the user chooses another one. */
    public static final TileArt DEFAULT = CLASSIC;

    private static final String PREFERENCE_KEY = "tileArt";
    private static final String PRINTED_EMBLEM = "+"; // file name suffix of the picture of a tile type with a pennant printed on it
    private static final String FILE_TYPE = ".jpg";
    private static volatile TileArt current = load();

    private final String folder;
    private final String nameKey;

    TileArt(String folder, String nameKey) {
        this.folder = folder;
        this.nameKey = nameKey;
    }

    /**
     * Returns the key of the name in the language files.
     * @return the key.
     */
    public String getNameKey() {
        return nameKey;
    }

    /**
     * Returns the art that the tiles are drawn with at the moment.
     * @return the art.
     */
    public static TileArt current() {
        return current;
    }

    /**
     * Reads the stored choice.
     * @return the art, {@link #DEFAULT} if none is stored.
     */
    public static TileArt load() {
        String stored = Preferences.userNodeForPackage(TileArt.class).get(PREFERENCE_KEY, DEFAULT.name());
        try {
            return valueOf(stored);
        } catch (IllegalArgumentException exception) {
            return DEFAULT;
        }
    }

    /**
     * Chooses the art, stores the choice and drops the cached tile images, so that the next tile that is drawn uses the new
     * art.
     * @param art is the art.
     */
    public static void select(TileArt art) {
        Preferences.userNodeForPackage(TileArt.class).put(PREFERENCE_KEY, art.name());
        current = art;
        TileImageScalingCache.clear();
    }

    /**
     * Loads the picture of a tile in this art.
     * @param tile is the tile, whose rotation and emblem decide which picture it is.
     * @return the picture at the resolution of the tile images, or null if this art is the scans or has no picture for the
     * type of the tile.
     */
    public Image load(Tile tile) {
        if (this == SCANS) {
            return null;
        }
        String name = tile.getType().getImageName();
        boolean emblem = tile.hasEmblem();
        String used = null;
        if (emblem && exists(name + PRINTED_EMBLEM)) {
            used = name + PRINTED_EMBLEM;
        } else if (exists(name)) {
            used = name;
        }
        if (used == null) {
            return null;
        }
        BufferedImage image = ImageLoadingUtil.makeCompatible(rotate(scale(read(used)), tile.getImageIndex()));
        if (emblem && !used.endsWith(PRINTED_EMBLEM) && !tile.getType().hasMark(TileMark.PRINTED_EMBLEM)) {
            return PaintShop.addEmblem(image);
        }
        return image;
    }

    private boolean exists(String name) {
        return TileArt.class.getClassLoader().getResource(folder + name + FILE_TYPE) != null;
    }

    private BufferedImage read(String name) {
        try (InputStream stream = TileArt.class.getClassLoader().getResourceAsStream(folder + name + FILE_TYPE)) {
            return ImageIO.read(stream);
        } catch (IOException exception) {
            throw new IllegalStateException("Cannot read the tile picture " + folder + name, exception);
        }
    }

    private static BufferedImage scale(BufferedImage source) {
        int size = GameSettings.TILE_RESOLUTION;
        BufferedImage result = new BufferedImage(size, size, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = result.createGraphics();
        graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        graphics.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        graphics.drawImage(source, 0, 0, size, size, null);
        graphics.dispose();
        return result;
    }

    private static BufferedImage rotate(BufferedImage source, int quarterTurns) {
        if (quarterTurns == 0) {
            return source;
        }
        int size = source.getWidth();
        BufferedImage result = new BufferedImage(size, size, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = result.createGraphics();
        graphics.drawImage(source, AffineTransform.getQuadrantRotateInstance(quarterTurns, size / 2.0, size / 2.0), null);
        graphics.dispose();
        return result;
    }
}
