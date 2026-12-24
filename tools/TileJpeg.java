import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.Arrays;
import java.util.Locale;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;

/**
 * Development tool: converts the PNG scans of the tiles to JPEG files, which are about ten times smaller.
 * Usage: java tools/TileJpeg.java TILES_DIR QUALITY [convert]
 * Without "convert" it only reports the sizes and the error of a sample. With "convert" it writes the JPEG next to each PNG
 * and deletes the PNG.
 */
public class TileJpeg {
    public static void main(String[] args) throws IOException {
        File directory = new File(args[0]);
        float quality = Float.parseFloat(args[1]);
        boolean convert = args.length > 2 && args[2].equals("convert");
        File[] files = directory.listFiles((dir, name) -> name.endsWith(".png"));
        Arrays.sort(files);
        long pngBytes = 0;
        long jpegBytes = 0;
        double worst = 0;
        double sumError = 0;
        int sampled = 0;
        int alpha = 0;
        for (int i = 0; i < files.length; i++) {
            BufferedImage image = ImageIO.read(files[i]);
            if (image.getColorModel().hasAlpha()) {
                alpha++; // only the rounded corners are transparent, they become black
            }
            BufferedImage rgb = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_RGB);
            rgb.getGraphics().drawImage(image, 0, 0, null);
            File target = new File(directory, files[i].getName().replace(".png", ".jpg"));
            byte[] bytes = encode(rgb, quality);
            pngBytes += files[i].length();
            jpegBytes += bytes.length;
            if (i % 12 == 0) {
                BufferedImage back = ImageIO.read(new java.io.ByteArrayInputStream(bytes));
                double error = meanError(rgb, back);
                sumError += error;
                worst = Math.max(worst, error);
                sampled++;
            }
            if (convert) {
                java.nio.file.Files.write(target.toPath(), bytes);
                files[i].delete();
            }
        }
        System.out.printf(Locale.ROOT, "%d files (%d with rounded corners), png %.1f MB, jpeg %.1f MB at quality %.2f, mean error %.2f of 255 (worst sampled %.2f)%n", files.length,
                alpha, pngBytes / 1048576.0, jpegBytes / 1048576.0, quality, sumError / Math.max(sampled, 1), worst);
    }

    private static byte[] encode(BufferedImage image, float quality) throws IOException {
        ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
        ImageWriteParam parameters = writer.getDefaultWriteParam();
        parameters.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
        parameters.setCompressionQuality(quality);
        java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
        try (ImageOutputStream stream = ImageIO.createImageOutputStream(bytes)) {
            writer.setOutput(stream);
            writer.write(null, new IIOImage(image, null, null), parameters);
        } finally {
            writer.dispose();
        }
        return bytes.toByteArray();
    }

    private static double meanError(BufferedImage a, BufferedImage b) {
        double sum = 0;
        for (int y = 0; y < a.getHeight(); y++) {
            for (int x = 0; x < a.getWidth(); x++) {
                int p = a.getRGB(x, y);
                int q = b.getRGB(x, y);
                sum += Math.abs(((p >> 16) & 255) - ((q >> 16) & 255)) + Math.abs(((p >> 8) & 255) - ((q >> 8) & 255)) + Math.abs((p & 255) - (q & 255));
            }
        }
        return sum / (3.0 * a.getWidth() * a.getHeight());
    }
}
