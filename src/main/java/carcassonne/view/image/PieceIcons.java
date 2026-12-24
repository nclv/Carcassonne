package carcassonne.view.image;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.swing.Icon;
import javax.swing.ImageIcon;

import carcassonne.model.MeepleKind;

/**
 * Draws the icons of the special pieces in the colour of a player at any size. The outlines are read from the resource
 * <code>meeple/pieces.txt</code>, which holds them as SVG paths.
 */
public final class PieceIcons {
    private static final String RESOURCE = "/meeple/pieces.txt";
    private static final Color OUTLINE = new Color(30, 30, 30);
    private static final Color DETAIL = Color.WHITE;
    private static final double MINIMAL_OUTLINE_PIXELS = 1.3; // small icons would otherwise get a hairline
    private static final Pattern PATH_TOKEN = Pattern.compile("[MmLlHhVvCcSsZz]|-?(?:\\d+\\.?\\d*|\\.\\d+)");
    private static final Map<MeepleKind, String> NAMES = Map.of(MeepleKind.LARGE, "big-follower", MeepleKind.MAYOR, "mayor", MeepleKind.WAGON,
            "wagon", MeepleKind.BARN, "barn", MeepleKind.BUILDER, "builder", MeepleKind.PIG, "pig");
    private static final Map<String, Piece> PIECES = load();
    private static final Map<String, ImageIcon> CACHE = new ConcurrentHashMap<>();

    private record Piece(Rectangle2D view, double strokeWidth, Path2D outline, Path2D detail) {
    }

    private PieceIcons() {
        // static access only
    }

    /**
     * Checks whether a kind of piece has a drawn icon. The other kinds use the meeple of the terrain.
     * @param kind is the kind.
     * @return true for the large meeple, the mayor, the wagon and the barn.
     */
    public static boolean hasIcon(MeepleKind kind) {
        return NAMES.containsKey(kind);
    }

    /**
     * Returns the icon of a piece.
     * @param kind is the kind of the piece, for which {@link #hasIcon(MeepleKind)} is true.
     * @param color is the colour of the player.
     * @param size is the edge length of the square icon in pixels.
     * @return the icon.
     */
    public static ImageIcon get(MeepleKind kind, Color color, int size) {
        return get(NAMES.get(kind), color, size);
    }

    /**
     * Returns the icon of a piece by the name it has in the resource.
     * @param name is the name, for example <code>wagon</code>.
     * @param color is the colour of the player.
     * @param size is the edge length of the square icon in pixels.
     * @return the icon.
     */
    public static ImageIcon get(String name, Color color, int size) {
        Piece piece = PIECES.get(name);
        if (piece == null) {
            throw new IllegalArgumentException("No icon for " + name);
        }
        int edge = Math.max(size, 1);
        return CACHE.computeIfAbsent(name + ":" + color.getRGB() + ":" + edge, _ -> new ImageIcon(draw(name, piece, color, edge)));
    }

    private static BufferedImage draw(String name, Piece piece, Color color, int size) {
        BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = image.createGraphics();
        render(graphics, name, piece, color, size);
        graphics.dispose();
        return image;
    }

    /**
     * Returns an icon that draws the piece when it is painted, so it stays sharp when the screen scales the window.
     * @param kind is the kind of the piece, for which {@link #hasIcon(MeepleKind)} is true.
     * @param color is the colour of the player.
     * @param size is the edge length of the square icon in pixels.
     * @return the icon.
     */
    public static Icon scalable(MeepleKind kind, Color color, int size) {
        String name = NAMES.get(kind);
        Piece piece = PIECES.get(name);
        if (piece == null) {
            throw new IllegalArgumentException("No icon for " + kind);
        }
        return new ScalableIcon(name, piece, color, Math.max(size, 1));
    }

    private record ScalableIcon(String name, Piece piece, Color color, int size) implements Icon {
        @Override
        public void paintIcon(Component component, Graphics graphics, int x, int y) {
            Graphics2D copy = (Graphics2D) graphics.create();
            copy.translate(x, y);
            render(copy, name, piece, color, size);
            copy.dispose();
        }

        @Override
        public int getIconWidth() {
            return size;
        }

        @Override
        public int getIconHeight() {
            return size;
        }
    }

    private static void render(Graphics2D graphics, String name, Piece piece, Color color, int size) {
        graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        graphics.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        Rectangle2D view = piece.view();
        double scale = size / Math.max(view.getWidth(), view.getHeight());
        graphics.translate((size - view.getWidth() * scale) / 2, (size - view.getHeight() * scale) / 2);
        graphics.scale(scale, scale);
        graphics.translate(-view.getX(), -view.getY());
        graphics.setColor(color);
        graphics.fill(piece.outline());
        if (piece.detail() != null) {
            graphics.setColor(DETAIL);
            graphics.fill(piece.detail());
        }
        graphics.setColor(OUTLINE);
        graphics.setStroke(new BasicStroke((float) Math.max(piece.strokeWidth(), MINIMAL_OUTLINE_PIXELS / scale), BasicStroke.CAP_ROUND,
                BasicStroke.JOIN_ROUND));
        graphics.draw(piece.outline());
        if ("big-follower".equals(name)) {
            graphics.setColor(DETAIL);
            graphics.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 15));
            graphics.drawString("2", 13, 22); // the large meeple counts as two
        }
    }

    private static Map<String, Piece> load() {
        Map<String, Piece> pieces = new HashMap<>();
        try (InputStream stream = PieceIcons.class.getResourceAsStream(RESOURCE)) {
            if (stream == null) {
                throw new IllegalStateException("Missing resource " + RESOURCE);
            }
            BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8));
            for (String line = reader.readLine(); line != null; line = reader.readLine()) {
                if (line.isBlank() || line.startsWith("#")) {
                    continue;
                }
                String[] columns = line.split("\t");
                String[] view = columns[1].trim().split("\\s+");
                Rectangle2D box = new Rectangle2D.Double(Double.parseDouble(view[0]), Double.parseDouble(view[1]), Double.parseDouble(view[2]),
                        Double.parseDouble(view[3]));
                Path2D detail = columns.length > 4 ? parsePath(columns[4]) : null;
                pieces.put(columns[0], new Piece(box, Double.parseDouble(columns[2]), parsePath(columns[3]), detail));
            }
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
        return pieces;
    }

    // reads the SVG path commands M, L, H, V, C, S and Z, absolute and relative
    private static Path2D parsePath(String data) {
        Path2D path = new Path2D.Double();
        List<String> tokens = new ArrayList<>();
        Matcher matcher = PATH_TOKEN.matcher(data);
        while (matcher.find()) {
            tokens.add(matcher.group());
        }
        int index = 0;
        char command = 'M';
        double[] point = new double[2]; // the current point
        double[] start = new double[2];
        double[] control = new double[2]; // the last control point, for the smooth curve
        while (index < tokens.size()) {
            if (Character.isLetter(tokens.get(index).charAt(0))) {
                command = tokens.get(index++).charAt(0);
            }
            double ox = Character.isLowerCase(command) ? point[0] : 0;
            double oy = Character.isLowerCase(command) ? point[1] : 0;
            switch (Character.toUpperCase(command)) {
                case 'M', 'L' -> {
                    point = new double[] {ox + number(tokens, index++), oy + number(tokens, index++)};
                    if (Character.toUpperCase(command) == 'M') {
                        path.moveTo(point[0], point[1]);
                        start = point;
                        command = Character.isLowerCase(command) ? 'l' : 'L'; // more pairs are line segments
                    } else {
                        path.lineTo(point[0], point[1]);
                    }
                    control = point;
                }
                case 'H' -> {
                    point = new double[] {ox + number(tokens, index++), point[1]};
                    path.lineTo(point[0], point[1]);
                    control = point;
                }
                case 'V' -> {
                    point = new double[] {point[0], oy + number(tokens, index++)};
                    path.lineTo(point[0], point[1]);
                    control = point;
                }
                case 'C', 'S' -> {
                    double x1 = 2 * point[0] - control[0];
                    double y1 = 2 * point[1] - control[1];
                    if (Character.toUpperCase(command) == 'C') {
                        x1 = ox + number(tokens, index++);
                        y1 = oy + number(tokens, index++);
                    }
                    double x2 = ox + number(tokens, index++);
                    double y2 = oy + number(tokens, index++);
                    point = new double[] {ox + number(tokens, index++), oy + number(tokens, index++)};
                    path.curveTo(x1, y1, x2, y2, point[0], point[1]);
                    control = new double[] {x2, y2};
                }
                case 'Z' -> {
                    path.closePath();
                    point = start;
                    control = start;
                }
                default -> throw new IllegalArgumentException("Unsupported path command " + command);
            }
        }
        return path;
    }

    private static double number(List<String> tokens, int index) {
        return Double.parseDouble(tokens.get(index));
    }
}
