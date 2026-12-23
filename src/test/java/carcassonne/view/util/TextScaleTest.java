package carcassonne.view.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.awt.Font;
import java.util.HashMap;
import java.util.Map;

import javax.swing.UIManager;
import javax.swing.plaf.FontUIResource;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Tests {@link TextScale}. Restores the fonts it changes, as the look and feel defaults are global.
 */
class TextScaleTest {
    private static final String KEY = "TextScaleTest.font";
    private final Map<Object, Object> originalFonts = new HashMap<>();

    @BeforeEach
    void rememberFonts() {
        for (Object key : UIManager.getDefaults().keySet()) {
            if (UIManager.get(key) instanceof Font font) {
                originalFonts.put(key, font);
            }
        }
        UIManager.put(KEY, new FontUIResource("Dialog", Font.PLAIN, 10));
    }

    @AfterEach
    void restoreFonts() {
        originalFonts.forEach(UIManager::put);
        originalFonts.forEach(UIManager.getLookAndFeelDefaults()::put);
        UIManager.put(KEY, null);
        TextScale.apply(1.0);
    }

    @Test
    void appliesTheFactorToFonts() {
        TextScale.apply(1.5);
        assertEquals(15, UIManager.getFont(KEY).getSize());
        assertEquals(Font.PLAIN, UIManager.getFont(KEY).getStyle());
        assertEquals(18, TextScale.scaled(12));
    }

    @Test
    void normalFactorChangesNothing() {
        Font before = UIManager.getFont(KEY);
        TextScale.apply(1.0);
        assertSame(before, UIManager.getFont(KEY));
        assertEquals(12, TextScale.scaled(12));
    }

    @Test
    void limitsTheFactor() {
        TextScale.apply(10.0);
        assertEquals(30, UIManager.getFont(KEY).getSize());
        TextScale.apply(0.1);
        assertEquals(12, TextScale.scaled(12));
    }
}
