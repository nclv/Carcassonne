package carcassonne.testutils;

import static org.junit.jupiter.api.Assertions.fail;

import java.awt.Component;
import java.awt.Container;
import java.awt.Window;
import java.awt.event.InputEvent;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import javax.imageio.ImageIO;
import javax.swing.AbstractButton;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JScrollBar;
import javax.swing.JScrollPane;
import javax.swing.MenuElement;
import javax.swing.SwingUtilities;

import carcassonne.view.main.MainView;

/**
 * Drives the windows of the running application from a test: finds windows and buttons, presses menu items, waits for
 * windows that appear on other threads and saves a picture of a window. It needs a screen.
 */
public final class WindowDriver {
    private static final long PATIENCE_MILLISECONDS = 20_000;
    private static final long POLL_MILLISECONDS = 100;

    private WindowDriver() {
        // private constructor ensures non-instantiability!
    }

    /**
     * Runs an action on the event dispatch thread and waits for its result.
     * @param action is the action.
     * @param <T> is the type of the result.
     * @return the result of the action.
     */
    public static <T> T onEdt(Supplier<T> action) {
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

    /**
     * Polls until the source gives something, because the windows change on other threads.
     * @param what names what is awaited, for the failure message.
     * @param source is polled on the event dispatch thread.
     * @param <T> is the type of the awaited value.
     * @return the first value that is neither null nor false.
     * @throws InterruptedException if the thread is interrupted.
     */
    public static <T> T await(String what, Supplier<T> source) throws InterruptedException {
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

    /**
     * Finds the visible main windows.
     * @return the main windows.
     */
    public static List<MainView> mainViews() {
        List<MainView> views = new ArrayList<>();
        for (Window window : Window.getWindows()) {
            if (window instanceof MainView view && view.isVisible()) {
                views.add(view);
            }
        }
        return views;
    }

    /**
     * Finds a visible dialog by its title.
     * @param title is the title.
     * @return the dialog or null.
     */
    public static JDialog dialog(String title) {
        for (Window window : Window.getWindows()) {
            if (window instanceof JDialog dialog && dialog.isVisible() && title.equals(dialog.getTitle())) {
                return dialog;
            }
        }
        return null;
    }

    /**
     * Finds a visible dialog that has a button with a text, for dialogs without a title.
     * @param buttonText is the text of the button.
     * @return the dialog or null.
     */
    public static JDialog dialogWithButton(String buttonText) {
        for (Window window : Window.getWindows()) {
            if (window instanceof JDialog dialog && dialog.isVisible()
                    && all(dialog, JButton.class).stream().anyMatch(it -> buttonText.equals(it.getText()))) {
                return dialog;
            }
        }
        return null;
    }

    /**
     * Finds all components of a type below a container.
     * @param container is the container.
     * @param type is the type.
     * @param <T> is the type.
     * @return the components in tree order.
     */
    public static <T extends Component> List<T> all(Container container, Class<T> type) {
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

    /**
     * Presses a button of a container, later on the event dispatch thread, because a button may open a window that blocks
     * it. A button that only listens to the mouse gets a press, a release and a click of the left mouse button in its
     * middle.
     * @param container is the container.
     * @param text is the text of the button.
     */
    public static void clickButton(Container container, String text) {
        JButton button = onEdt(() -> all(container, JButton.class).stream().filter(it -> text.equals(it.getText())).findFirst().orElse(null));
        if (button == null) {
            throw new AssertionError("no button \"" + text + "\"");
        }
        SwingUtilities.invokeLater(() -> {
            if (button.getActionListeners().length > 0) {
                button.doClick();
                return;
            }
            int x = button.getWidth() / 2;
            int y = button.getHeight() / 2;
            long now = System.currentTimeMillis();
            button.dispatchEvent(
                    new MouseEvent(button, MouseEvent.MOUSE_PRESSED, now, InputEvent.BUTTON1_DOWN_MASK, x, y, 1, false, MouseEvent.BUTTON1));
            button.dispatchEvent(new MouseEvent(button, MouseEvent.MOUSE_RELEASED, now, 0, x, y, 1, false, MouseEvent.BUTTON1));
            button.dispatchEvent(new MouseEvent(button, MouseEvent.MOUSE_CLICKED, now, 0, x, y, 1, false, MouseEvent.BUTTON1));
        });
    }

    /**
     * Presses a menu item of a menu bar later on the event dispatch thread, because the item may open a window that blocks
     * it.
     * @param bar is the menu bar.
     * @param text is the text of the item.
     */
    public static void click(JMenuBar bar, String text) {
        List<AbstractButton> items = new ArrayList<>();
        for (MenuElement element : bar.getSubElements()) {
            collect(element, items);
        }
        AbstractButton item = items.stream().filter(it -> text.equals(it.getText())).findFirst()
                .orElseThrow(() -> new AssertionError("no menu item \"" + text + "\""));
        SwingUtilities.invokeLater(item::doClick);
    }

    /**
     * Saves a picture of a window as a PNG file.
     * @param window is the window.
     * @param directory is the folder of the picture, created if needed.
     * @param name is the name of the file without the extension.
     * @throws IOException if the file cannot be written.
     */
    public static void shot(Window window, File directory, String name) throws IOException {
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
        ImageIO.write(image, "png", new File(directory, name + ".png"));
    }

    /**
     * Saves one picture for every screenful of a dialog with a scroll pane, from the top to the end. The first scroll pane
     * of the dialog is scrolled, and put back to the top afterwards.
     * @param dialog is the dialog.
     * @param directory is the folder of the pictures.
     * @param name is the start of the file names; the page number is added.
     * @throws IOException if a file cannot be written.
     * @throws InterruptedException if the thread is interrupted.
     */
    public static void shotPages(JDialog dialog, File directory, String name) throws IOException, InterruptedException {
        JScrollBar bar = onEdt(() -> all(dialog, JScrollPane.class).get(0).getVerticalScrollBar());
        int page = 1;
        boolean more = true;
        while (more) {
            Thread.sleep(200); // lets the page paint
            shot(dialog, directory, name + "-" + page++);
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
}
