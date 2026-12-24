package carcassonne.view;

import static carcassonne.testutils.WindowDriver.all;
import static carcassonne.testutils.WindowDriver.await;
import static carcassonne.testutils.WindowDriver.click;
import static carcassonne.testutils.WindowDriver.clickButton;
import static carcassonne.testutils.WindowDriver.dialog;
import static carcassonne.testutils.WindowDriver.mainViews;
import static carcassonne.testutils.WindowDriver.onEdt;
import static carcassonne.testutils.WindowDriver.shotPages;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.GraphicsEnvironment;
import java.awt.Window;
import java.io.File;
import java.util.concurrent.TimeUnit;

import javax.swing.JDialog;
import javax.swing.JEditorPane;
import javax.swing.JScrollPane;
import javax.swing.text.BadLocationException;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.condition.DisabledIf;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import carcassonne.model.tile.Expansion;
import carcassonne.settings.GameSettings;
import carcassonne.util.Messages;
import carcassonne.view.main.MainView;
import carcassonne.view.util.TextScale;

/**
 * Opens the rules window from the menu of the real application and saves a picture of it, once for the base game and
 * once with every expansion and option. It needs a screen and drives the application of the whole JVM, so run it alone,
 * for example with {@code -Dtest=RulesWindowTest}. It only runs when {@code CARCASSONNE_SHOT_DIR} is set, to the folder
 * for the pictures. {@code CARCASSONNE_SHOT_LANGUAGE} (en or fr) and {@code CARCASSONNE_SHOT_SCALE} (the text size)
 * choose how the window looks. The language and the text size that it changes are restored afterwards.
 */
@EnabledIfEnvironmentVariable(named = "CARCASSONNE_SHOT_DIR", matches = ".+")
@DisabledIf("isHeadless")
class RulesWindowTest {
    private static final String SHOT_DIRECTORY = System.getenv("CARCASSONNE_SHOT_DIR");
    private static final String LANGUAGE = System.getenv().getOrDefault("CARCASSONNE_SHOT_LANGUAGE", "en");
    private static final double SCALE = Double.parseDouble(System.getenv().getOrDefault("CARCASSONNE_SHOT_SCALE", "1.0"));

    static boolean isHeadless() {
        return GraphicsEnvironment.isHeadless();
    }

    @Test
    @Timeout(value = 2, unit = TimeUnit.MINUTES)
    @DisplayName("The rules window opens from the Help menu, shows the rules of the settings and fits on the screen")
    void testRulesWindow() throws Exception {
        double previousScale = TextScale.load();
        String previousLanguage = Messages.loadPreference();
        File directory = new File(SHOT_DIRECTORY);
        try {
            TextScale.save(SCALE);
            Messages.savePreference(LANGUAGE);
            SwingApplication.launch();
            MainView window = await("the main window", () -> mainViews().stream().findFirst().orElse(null));
            GameSettings settings = window.getController().getSettings();

            JDialog base = openRules(window);
            String basePage = plainTextOf(base);
            assertTrue(basePage.contains(Messages.get("rules.intro")));
            assertFalse(basePage.contains(Expansion.ABBEY_AND_MAYOR.getName()), "The base game has no expansion section");
            assertFits(base);
            shotPages(base, directory, "rules-base-" + LANGUAGE + "-" + SCALE);
            clickButton(base, Messages.get("settings.close"));

            onEdt(() -> {
                for (Expansion expansion : Expansion.values()) {
                    expansion.addTo(settings.getTileDistribution());
                }
                settings.setKingAndRobber(true);
                settings.setAllowFortifying(true);
                return null;
            });
            JDialog full = openRules(window);
            String fullPage = plainTextOf(full);
            for (Expansion expansion : Expansion.values()) {
                assertTrue(fullPage.contains(expansion.getName()), expansion.name());
            }
            assertTrue(fullPage.contains(Messages.get("rules.king")));
            assertFits(full);
            shotPages(full, directory, "rules-all-" + LANGUAGE + "-" + SCALE);
            clickButton(full, Messages.get("settings.close"));
        } finally {
            for (Window each : Window.getWindows()) {
                each.dispose();
            }
            TextScale.save(previousScale);
            Messages.savePreference(previousLanguage);
        }
    }

    private static JDialog openRules(MainView window) throws InterruptedException {
        click(window.getJMenuBar(), Messages.get("menu.rules"));
        JDialog dialog = await("the rules window", () -> dialog(Messages.get("rules.title")));
        await("the text of the rules", () -> plainText(dialog).contains(Messages.get("rules.heading.turn")));
        Thread.sleep(300); // lets the page lay out before the picture
        return dialog;
    }

    // the window and its page must be fully on the screen and the page must not need a sideways scrollbar
    private static void assertFits(JDialog dialog) {
        onEdt(() -> {
            var screen = dialog.getGraphicsConfiguration().getBounds();
            assertTrue(screen.contains(dialog.getBounds()), "The window is on the screen");
            JScrollPane scrollPane = all(dialog, JScrollPane.class).get(0);
            assertFalse(scrollPane.getHorizontalScrollBar().isVisible(), "No sideways scrolling");
            assertEquals(dialog.getTitle(), Messages.get("rules.title"));
            return null;
        });
    }

    private static String plainTextOf(JDialog dialog) {
        return onEdt(() -> plainText(dialog));
    }

    // the displayed words without the markup, whose line breaks are chosen by the editor kit
    private static String plainText(JDialog dialog) {
        try {
            var document = all(dialog, JEditorPane.class).get(0).getDocument();
            return document.getText(0, document.getLength()).replaceAll("\\s+", " ");
        } catch (BadLocationException exception) {
            throw new AssertionError(exception);
        }
    }
}
