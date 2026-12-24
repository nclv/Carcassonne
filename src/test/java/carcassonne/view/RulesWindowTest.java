package carcassonne.view;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.awt.Component;
import java.awt.Container;
import java.awt.GraphicsEnvironment;
import java.awt.Window;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import javax.imageio.ImageIO;
import javax.swing.AbstractButton;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JEditorPane;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JScrollBar;
import javax.swing.JScrollPane;
import javax.swing.MenuElement;
import javax.swing.SwingUtilities;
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
    private static final long PATIENCE_MILLISECONDS = 20_000;
    private static final long POLL_MILLISECONDS = 100;

    static boolean isHeadless() {
        return GraphicsEnvironment.isHeadless();
    }

    @Test
    @Timeout(value = 2, unit = TimeUnit.MINUTES)
    @DisplayName("The rules window opens from the Help menu, shows the rules of the settings and fits on the screen")
    void testRulesWindow() throws Exception {
        double previousScale = TextScale.load();
        String previousLanguage = Messages.loadPreference();
        try {
            TextScale.save(SCALE);
            Messages.savePreference(LANGUAGE);
            SwingApplication.launch();
            MainView window = await("the main window", () -> mainViews().stream().findFirst().orElse(null));
            GameSettings settings = window.getController().getSettings();

            JDialog base = openRules(window);
            String basePage = pageOf(base);
            assertTrue(basePage.contains(Messages.get("rules.intro")));
            assertFalse(basePage.contains(Expansion.ABBEY_AND_MAYOR.getName()), "The base game has no expansion section");
            assertFits(base);
            shotPages(base, "rules-base");
            close(base);

            onEdt(() -> {
                for (Expansion expansion : Expansion.values()) {
                    expansion.addTo(settings.getTileDistribution());
                }
                settings.setKingAndRobber(true);
                settings.setAllowFortifying(true);
                return null;
            });
            JDialog full = openRules(window);
            String fullPage = pageOf(full);
            for (Expansion expansion : Expansion.values()) {
                assertTrue(fullPage.contains(expansion.getName()), expansion.name());
            }
            assertTrue(fullPage.contains(Messages.get("rules.king")));
            assertFits(full);
            shotPages(full, "rules-all");
            close(full);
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

    private static void close(JDialog dialog) {
        onEdt(() -> {
            all(dialog, JButton.class).get(0).doClick();
            return null;
        });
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

    private static String pageOf(JDialog dialog) {
        return onEdt(() -> plainText(dialog));
    }

    // the displayed words without the markup, whose line breaks are chosen by the editor kit
    private static String plainText(JDialog dialog) {
        try {
            var document = pane(dialog).getDocument();
            return document.getText(0, document.getLength()).replaceAll("\\s+", " ");
        } catch (BadLocationException exception) {
            throw new AssertionError(exception);
        }
    }

    private static JEditorPane pane(JDialog dialog) {
        return all(dialog, JEditorPane.class).get(0);
    }

    private static List<MainView> mainViews() {
        List<MainView> views = new ArrayList<>();
        for (Window window : Window.getWindows()) {
            if (window instanceof MainView view && view.isVisible()) {
                views.add(view);
            }
        }
        return views;
    }

    private static JDialog dialog(String title) {
        for (Window window : Window.getWindows()) {
            if (window instanceof JDialog dialog && dialog.isVisible() && title.equals(dialog.getTitle())) {
                return dialog;
            }
        }
        return null;
    }

    private static <T extends Component> List<T> all(Container container, Class<T> type) {
        List<T> found = new ArrayList<>();
        for (Component component : container.getComponents()) {
            if (type.isInstance(component)) {
                found.add(type.cast(component));
            }
            if (component instanceof Container child) {
                found.addAll(all(child, type));
            }
        }
        return found;
    }

    private static void click(JMenuBar bar, String text) {
        List<AbstractButton> items = new ArrayList<>();
        for (MenuElement element : bar.getSubElements()) {
            collect(element, items);
        }
        AbstractButton item = items.stream().filter(it -> text.equals(it.getText())).findFirst()
                .orElseThrow(() -> new AssertionError("no menu item \"" + text + "\""));
        SwingUtilities.invokeLater(item::doClick);
    }

    private static void collect(MenuElement element, List<AbstractButton> items) {
        if (element instanceof AbstractButton button) {
            items.add(button);
        }
        for (MenuElement child : element.getSubElements()) {
            collect(child, items);
        }
        if (element instanceof JMenu menu) {
            for (Component component : menu.getMenuComponents()) {
                if (component instanceof MenuElement child) {
                    collect(child, items);
                }
            }
        }
    }

    private static <T> T onEdt(Supplier<T> action) {
        if (SwingUtilities.isEventDispatchThread()) {
            return action.get();
        }
        Object[] result = new Object[1];
        Throwable[] failure = new Throwable[1];
        try {
            SwingUtilities.invokeAndWait(() -> {
                try {
                    result[0] = action.get();
                } catch (Throwable throwable) {
                    failure[0] = throwable;
                }
            });
        } catch (Exception exception) {
            throw new AssertionError(exception);
        }
        if (failure[0] != null) {
            throw new AssertionError(failure[0]);
        }
        @SuppressWarnings("unchecked")
        T value = (T) result[0];
        return value;
    }

    private static <T> T await(String what, Supplier<T> source) throws InterruptedException {
        long end = System.currentTimeMillis() + PATIENCE_MILLISECONDS;
        while (System.currentTimeMillis() < end) {
            T value = onEdt(source);
            if (value != null && !Boolean.FALSE.equals(value)) {
                return value;
            }
            Thread.sleep(POLL_MILLISECONDS);
        }
        fail("Gave up waiting for " + what);
        return null;
    }

    // one picture for every screenful of the text, from the top to the end
    private static void shotPages(JDialog dialog, String name) throws IOException, InterruptedException {
        JScrollBar bar = onEdt(() -> all(dialog, JScrollPane.class).get(0).getVerticalScrollBar());
        int page = 1;
        boolean more = true;
        while (more) {
            Thread.sleep(200);
            shot(dialog, name + "-" + page++);
            more = onEdt(() -> {
                int before = bar.getValue();
                bar.setValue(before + bar.getVisibleAmount());
                return bar.getValue() > before;
            });
        }
        onEdt(() -> {
            bar.setValue(0);
            return null;
        });
    }

    private static void shot(Window window, String name) throws IOException {
        File directory = new File(SHOT_DIRECTORY);
        directory.mkdirs();
        BufferedImage image = onEdt(() -> {
            double factor = window.getGraphicsConfiguration().getDefaultTransform().getScaleX();
            BufferedImage painted = new BufferedImage((int) Math.ceil(window.getWidth() * factor), (int) Math.ceil(window.getHeight() * factor),
                    BufferedImage.TYPE_INT_RGB);
            var graphics = painted.createGraphics();
            graphics.scale(factor, factor);
            window.paint(graphics);
            graphics.dispose();
            return painted;
        });
        ImageIO.write(image, "png", new File(directory, String.format("%s-%s-%s.png", name, LANGUAGE, SCALE)));
    }
}
