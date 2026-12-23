package carcassonne.view.util;

import java.awt.Font;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.prefs.Preferences;

import javax.swing.UIDefaults;
import javax.swing.UIManager;
import javax.swing.plaf.FontUIResource;

/**
 * Scales the text of the whole user interface. The factor is stored in the user preferences and applied once at
 * startup, before the first component is created, so a change takes effect with the next start.
 */
public final class TextScale {
    /** The factors offered to the user, smallest first. */
    public static final List<Map.Entry<String, Double>> CHOICES = List.of(Map.entry("Normal", 1.0), Map.entry("Large", 1.25),
            Map.entry("Larger", 1.5), Map.entry("Largest", 2.0));

    private static final String PREFERENCE_KEY = "textScale";
    private static final double MINIMUM = 1.0;
    private static final double MAXIMUM = 3.0;
    private static final double NORMAL = 1.0;
    private static double current = NORMAL;

    private TextScale() {
        // private constructor ensures non-instantiability!
    }

    /**
     * Reads the stored factor.
     * @return the factor, {@value #NORMAL} if none is stored or the stored value is invalid.
     */
    public static double load() {
        return clamp(Preferences.userNodeForPackage(TextScale.class).getDouble(PREFERENCE_KEY, NORMAL));
    }

    /**
     * Stores the factor for the next start.
     * @param factor is the factor, limited to 1 to 3.
     */
    public static void save(double factor) {
        Preferences.userNodeForPackage(TextScale.class).putDouble(PREFERENCE_KEY, clamp(factor));
    }

    /**
     * Multiplies the size of every font of the current look and feel and remembers the factor for {@link #scaled(int)}.
     * Call it once, after choosing the look and feel and before creating components, as calling it again compounds.
     * @param factor is the factor, limited to 1 to 3.
     */
    public static void apply(double factor) {
        current = clamp(factor);
        if (current == NORMAL) {
            return;
        }
        Map<Object, Font> scaledFonts = new HashMap<>();
        for (Object key : new ArrayList<>(UIManager.getDefaults().keySet())) {
            if (UIManager.get(key) instanceof Font font) {
                scaledFonts.put(key, new FontUIResource(font.deriveFont(font.getSize2D() * (float) current)));
            }
        }
        // Nimbus styles read the look and feel table, so both tables get the scaled fonts.
        UIDefaults lookAndFeelDefaults = UIManager.getLookAndFeelDefaults();
        scaledFonts.forEach((key, font) -> {
            lookAndFeelDefaults.put(key, font);
            UIManager.put(key, font);
        });
    }

    /**
     * Scales a size in points by the applied factor.
     * @param points is the unscaled size.
     * @return the scaled size, rounded.
     */
    public static int scaled(int points) {
        return (int) Math.round(points * current);
    }

    private static double clamp(double factor) {
        if (Double.isNaN(factor)) {
            return NORMAL;
        }
        return Math.max(MINIMUM, Math.min(MAXIMUM, factor));
    }
}
