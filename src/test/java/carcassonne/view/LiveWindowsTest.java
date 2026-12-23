package carcassonne.view;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.awt.Component;
import java.awt.Container;
import java.awt.GraphicsEnvironment;
import java.awt.Point;
import java.awt.Toolkit;
import java.awt.Window;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.StringSelection;
import java.awt.event.InputEvent;
import java.awt.event.MouseEvent;
import java.awt.event.WindowEvent;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import java.util.prefs.Preferences;
import java.util.regex.Pattern;

import javax.imageio.ImageIO;
import javax.swing.AbstractButton;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.MenuElement;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.condition.DisabledIf;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import carcassonne.settings.GameSettings;
import carcassonne.util.Messages;
import carcassonne.view.main.MainView;
import carcassonne.view.tertiary.HostGameDialog;
import carcassonne.view.util.TextScale;

/**
 * Plays through the real windows against a real relay: one computer hosts, another joins with the short code and the
 * three words, they chat, the player folds the chat away and sees the unread count, resizes it, leaves and comes back
 * with the long code. It needs a screen and drives the application of the whole JVM, so run it alone, for example with
 * {@code -Dtest=LiveWindowsTest}. It only runs when {@code CARCASSONNE_RELAY_HOST} is set, for example to
 * {@code localhost:8787} for a relay on the local machine. Optional: {@code CARCASSONNE_SHOT_DIR} saves a PNG of every
 * step, {@code CARCASSONNE_SHOT_LANGUAGE} (en or fr) and {@code CARCASSONNE_SHOT_SCALE} (the text size) choose how the
 * windows look. The settings that it changes (relay, name, language, text size, clipboard) are restored afterwards.
 */
@EnabledIfEnvironmentVariable(named = "CARCASSONNE_RELAY_HOST", matches = ".+")
@DisabledIf("isHeadless")
class LiveWindowsTest {
    private static final String RELAY = System.getenv("CARCASSONNE_RELAY_HOST");
    private static final String SHOT_DIRECTORY = System.getenv("CARCASSONNE_SHOT_DIR");
    private static final String LANGUAGE = System.getenv().getOrDefault("CARCASSONNE_SHOT_LANGUAGE", "en");
    private static final double SCALE = Double.parseDouble(System.getenv().getOrDefault("CARCASSONNE_SHOT_SCALE", "1.0"));
    private static final long PATIENCE_MILLISECONDS = 20_000;
    private static final long POLL_MILLISECONDS = 100;
    private static final Pattern CODE = Pattern.compile("[a-z]+-[a-z]+-[a-z]+");
    private static final Pattern WORDS = Pattern.compile("[a-z]+ [a-z]+ [a-z]+");
    private static final String GUEST_NAME = "Bob";
    private static final String LONG_CODE_PREFIX = "carcassonne1/";
    private static final String[] PREFERENCES = {"relayHost", "relayAccessKey", "playerName"};

    private int shots;

    static boolean isHeadless() {
        return GraphicsEnvironment.isHeadless();
    }

    @Test
    @Timeout(value = 4, unit = TimeUnit.MINUTES)
    @DisplayName("Host and player go through the real windows: invitation, refusal, approval, chat, folded chat, resizing, leaving and returning")
    void testScenario() throws Exception {
        Preferences preferences = Preferences.userNodeForPackage(HostGameDialog.class);
        String[] previous = new String[PREFERENCES.length];
        for (int i = 0; i < PREFERENCES.length; i++) {
            previous[i] = preferences.get(PREFERENCES[i], null);
        }
        double previousScale = TextScale.load();
        String previousLanguage = Messages.loadPreference();
        String previousClipboard = readClipboard();
        try {
            TextScale.save(SCALE);
            Messages.savePreference(LANGUAGE);
            SwingApplication.launch();
            MainView host = await("the main window", () -> mainViews().stream().findFirst().orElse(null));
            GameSettings settings = host.getController().getSettings();
            onEdt(() -> {
                settings.setNumberOfPlayers(2);
                settings.setPlayerComputerControlled(false, 0);
                settings.setPlayerComputerControlled(false, 1);
                return null;
            });
            HostGameDialog hostDialog = openHostDialog(host);
            String invitation = connect(hostDialog);
            refuseOnce(host, invitation);
            MainView guest = joinWithInvitation(host, invitation);
            start(hostDialog);
            chat(host, guest);
            foldAndResize(host, guest);
            String longCode = await("the long code", () -> all(hostDialog, JTextField.class).stream().map(JTextField::getText)
                    .filter(text -> text.startsWith(LONG_CODE_PREFIX)).findFirst().orElse(null));
            leaveAndReturn(host, guest, longCode);
        } finally {
            for (Window window : Window.getWindows()) {
                window.dispose();
            }
            for (int i = 0; i < PREFERENCES.length; i++) {
                if (previous[i] == null) {
                    preferences.remove(PREFERENCES[i]);
                } else {
                    preferences.put(PREFERENCES[i], previous[i]);
                }
            }
            TextScale.save(previousScale);
            Messages.savePreference(previousLanguage);
            if (previousClipboard != null) {
                Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(previousClipboard), null);
            }
        }
    }

    private HostGameDialog openHostDialog(MainView host) throws Exception {
        click(host.getJMenuBar(), Messages.get("menu.host"));
        HostGameDialog dialog = await("the host window", () -> Arrays.stream(Window.getWindows())
                .filter(it -> it instanceof HostGameDialog && it.isVisible()).map(HostGameDialog.class::cast).findFirst().orElse(null));
        shot(dialog, "host-idle");
        return dialog;
    }

    // connects to the relay and returns the short code of the invitation
    private String connect(HostGameDialog dialog) throws Exception {
        JTextField relay = fieldAfter(dialog, Messages.get("net.host.relay"));
        onEdt(() -> {
            relay.setText(RELAY);
            return null;
        });
        onEdt(() -> {
            button(dialog, Messages.get("net.host.connect")).doClick();
            return null;
        });
        String code = await("the invitation code", () -> all(dialog, JLabel.class).stream().map(JLabel::getText)
                .filter(text -> text != null && CODE.matcher(text).matches()).findFirst().orElse(null));
        shot(dialog, "host-invitation");
        return code;
    }

    // a player asks to join, the host refuses: the player is told, and the invitation can still be used
    private void refuseOnce(MainView host, String code) throws Exception {
        askToJoin(host, code, GUEST_NAME);
        JDialog asking = await("the request window", () -> dialog(Messages.get("net.visit.title")));
        shot(asking, "host-asks");
        onEdt(() -> {
            button(asking, Messages.get("net.visit.refuse")).doClick();
            return null;
        });
        JDialog message = await("the message about the refusal", () -> modalDialog());
        shot(message, "player-refused");
        onEdt(() -> {
            button(message, UIManager.getString("OptionPane.okButtonText")).doClick();
            return null;
        });
    }

    // joins with the short code and the three words, and returns the window of the player
    private MainView joinWithInvitation(MainView host, String code) throws Exception {
        askToJoin(host, code, GUEST_NAME);
        JDialog waiting = await("the window with the words", () -> dialog(Messages.get("net.verify.title")));
        JDialog asking = await("the request window", () -> dialog(Messages.get("net.visit.title")));
        String words = onEdt(() -> all(waiting, JLabel.class).stream().map(JLabel::getText)
                .filter(text -> text != null && WORDS.matcher(text).matches()).findFirst().orElse(""));
        assertFalse(words.isEmpty(), "the player sees three words");
        shot(waiting, "player-waiting");
        JTextField typed = onEdt(() -> all(asking, JTextField.class).get(0));
        JButton allow = onEdt(() -> button(asking, Messages.get("net.visit.allow")));
        assertFalse(onEdt(allow::isEnabled), "nothing typed yet");
        onEdt(() -> {
            typed.setText("wrong words here");
            return null;
        });
        assertFalse(onEdt(allow::isEnabled), "the wrong words do not let the player in");
        onEdt(() -> {
            typed.setText(words.toUpperCase().replace(' ', ','));
            return null;
        });
        assertTrue(onEdt(allow::isEnabled), "the same words, however they are written, do");
        shot(asking, "host-words-match");
        onEdt(() -> {
            allow.doClick();
            return null;
        });
        String title = Messages.format("net.join.window", Messages.format("net.join.joined", 2));
        MainView guest = await("the window of the player",
                () -> mainViews().stream().filter(it -> it != host && title.equals(it.getTitle())).findFirst().orElse(null));
        return guest;
    }

    private void start(HostGameDialog dialog) throws Exception {
        JButton start = onEdt(() -> button(dialog, Messages.get("net.host.start")));
        await("the player to be counted as joined", () -> start.isEnabled() ? start : null);
        shot(dialog, "host-joined");
        onEdt(() -> {
            start.doClick();
            return null;
        });
    }

    private void chat(MainView host, MainView guest) throws Exception {
        say(guest, "Hi from the player");
        await("the message on the host", () -> chatText(host).contains(GUEST_NAME + ": Hi from the player") ? "yes" : null);
        await("the right name on the player's own screen", () -> chatText(guest).contains(GUEST_NAME + ": Hi from the player") ? "yes" : null);
        say(host, "Hello from the host");
        await("the message on the player", () -> chatText(guest).contains("Hello from the host") ? "yes" : null);
        assertTrue(onEdt(() -> chatText(guest)).contains("(" + Messages.get("net.chat.host") + ")"), "the player sees who the host is");
        shot(host, "game-host");
        shot(guest, "game-player");
    }

    private void foldAndResize(MainView host, MainView guest) throws Exception {
        JTextField input = onEdt(() -> chatInput(guest));
        onEdt(() -> {
            button(guest, Messages.get("net.chat.hide")).doClick();
            return null;
        });
        await("the chat to fold away", () -> input.isShowing() ? null : "yes");
        say(host, "Are you there?");
        await("the unread count", () -> all(guest, JLabel.class).stream()
                .filter(it -> it.isShowing() && Messages.format("net.chat.unread", 1).equals(it.getText())).findFirst().orElse(null));
        shot(guest, "chat-folded-with-unread");
        onEdt(() -> {
            button(guest, Messages.get("net.chat.show")).doClick();
            return null;
        });
        await("the chat to open", () -> input.isShowing() ? "yes" : null);
        assertTrue(
                onEdt(() -> all(guest, JLabel.class).stream()
                        .noneMatch(it -> it.isShowing() && Messages.format("net.chat.unread", 1).equals(it.getText()))),
                "opening the chat clears the unread count");

        JTextArea log = onEdt(() -> chatLog(guest));
        int before = onEdt(() -> scroll(log).getHeight());
        drag(guest, -80);
        int taller = await("a taller chat", () -> onEdt(() -> scroll(log).getHeight()) > before ? onEdt(() -> scroll(log).getHeight()) : null);
        shot(guest, "chat-taller");
        drag(guest, 400);
        int shorter = await("a shorter chat", () -> onEdt(() -> scroll(log).getHeight()) < taller ? onEdt(() -> scroll(log).getHeight()) : null);
        assertTrue(shorter > 0, "the chat keeps a minimum height");
        shot(guest, "chat-shorter");
    }

    private void leaveAndReturn(MainView host, MainView guest, String longCode) throws Exception {
        onEdt(() -> {
            guest.dispatchEvent(new WindowEvent(guest, WindowEvent.WINDOW_CLOSING));
            return null;
        });
        await("the host to be told that the player left", () -> chatText(host).contains(Messages.format("net.chat.left", GUEST_NAME)) ? "yes" : null);
        shot(host, "host-after-leave");
        askToJoin(host, longCode, GUEST_NAME);
        String title = Messages.format("net.join.window", Messages.format("net.join.joined", 2));
        MainView again = await("the window of the returning player",
                () -> mainViews().stream().filter(it -> it != host && it != guest && title.equals(it.getTitle())).findFirst().orElse(null));
        await("the host to be told that the player is back",
                () -> chatText(host).contains(Messages.format("net.chat.back", GUEST_NAME)) ? "yes" : null);
        say(again, "I am back");
        await("the message of the returned player", () -> chatText(host).contains(GUEST_NAME + ": I am back") ? "yes" : null);
        shot(host, "host-after-return");
        shot(again, "player-after-return");
    }

    // opens the dialog of a player, fills it and presses OK
    private void askToJoin(MainView host, String code, String name) throws Exception {
        onEdt(() -> {
            Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(code), null);
            return null;
        });
        click(host.getJMenuBar(), Messages.get("menu.join"));
        JDialog join = await("the join window", () -> modalDialog());
        JTextField nameField = onEdt(() -> fieldAfter(join, Messages.get("net.join.name")));
        JTextField relayField = onEdt(() -> fieldAfter(join, Messages.get("net.join.relay")));
        JTextField codeField = onEdt(() -> fieldAfter(join, Messages.get("net.join.code")));
        onEdt(() -> {
            nameField.setText(name);
            relayField.setText(RELAY);
            codeField.setText(code);
            return null;
        });
        shot(join, code.startsWith(LONG_CODE_PREFIX) ? "join-long-code" : "join-short-code");
        onEdt(() -> {
            button(join, UIManager.getString("OptionPane.okButtonText")).doClick();
            return null;
        });
    }

    private void say(MainView view, String text) throws Exception {
        JTextField input = onEdt(() -> chatInput(view));
        onEdt(() -> {
            input.setText(text);
            input.postActionEvent();
            return null;
        });
    }

    // drags the top edge of the chat of a window up (negative) or down (positive) by a number of pixels
    private void drag(MainView view, int pixels) throws Exception {
        onEdt(() -> {
            JPanel handle = all(view, JPanel.class).stream().filter(it -> Messages.get("net.chat.resizeTip").equals(it.getToolTipText())).findFirst()
                    .orElseThrow();
            Point screen = handle.getLocationOnScreen();
            int x = screen.x + 2;
            int y = screen.y + 2;
            long now = System.currentTimeMillis();
            int modifiers = InputEvent.BUTTON1_DOWN_MASK;
            handle.dispatchEvent(new MouseEvent(handle, MouseEvent.MOUSE_PRESSED, now, modifiers, 2, 2, x, y, 1, false, MouseEvent.BUTTON1));
            handle.dispatchEvent(new MouseEvent(handle, MouseEvent.MOUSE_DRAGGED, now + 1, modifiers, 2, 2 + pixels, x, y + pixels, 0, false,
                    MouseEvent.NOBUTTON));
            return null;
        });
    }

    private static JTextArea chatLog(MainView view) {
        return all(view, JTextArea.class).get(0);
    }

    private static String chatText(MainView view) {
        return onEdt(() -> chatLog(view).getText());
    }

    private static JTextField chatInput(MainView view) {
        return all(view, JTextField.class).stream().filter(it -> Messages.get("net.chat.tip").equals(it.getToolTipText())).findFirst().orElseThrow();
    }

    private static JScrollPane scroll(JTextArea log) {
        return (JScrollPane) SwingUtilities.getAncestorOfClass(JScrollPane.class, log);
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

    // a visible dialog of the application with this title, not the host window
    private static JDialog dialog(String title) {
        for (Window window : Window.getWindows()) {
            if (window instanceof JDialog dialog && dialog.isVisible() && title.equals(dialog.getTitle())) {
                return dialog;
            }
        }
        return null;
    }

    // a visible modal dialog: a question or a message
    private static JDialog modalDialog() {
        for (Window window : Window.getWindows()) {
            if (window instanceof JDialog dialog && dialog.isVisible() && dialog.isModal()) {
                return dialog;
            }
        }
        return null;
    }

    private static JButton button(Container container, String text) {
        return all(container, JButton.class).stream().filter(it -> text.equals(it.getText())).findFirst()
                .orElseThrow(() -> new AssertionError("no button \"" + text + "\""));
    }

    // the text field that follows the label with this text in the same panel
    private static JTextField fieldAfter(Container container, String labelText) {
        for (JLabel label : all(container, JLabel.class)) {
            if (labelText.equals(label.getText()) && label.getParent() != null) {
                Component[] siblings = label.getParent().getComponents();
                for (int i = 0; i < siblings.length; i++) {
                    if (siblings[i] == label) {
                        for (int next = i + 1; next < siblings.length; next++) {
                            if (siblings[next] instanceof JTextField field) {
                                return field;
                            }
                        }
                    }
                }
            }
        }
        throw new AssertionError("no field after the label \"" + labelText + "\"");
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

    // presses an item of the menu bar later, because the item may open a window that blocks the event dispatch thread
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

    // polls until the source gives something, because the windows change on other threads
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

    private void shot(Window window, String name) throws IOException {
        if (SHOT_DIRECTORY == null) {
            return;
        }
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
        ImageIO.write(image, "png", new File(directory, String.format("%02d-%s-%s-%s.png", ++shots, name, LANGUAGE, SCALE)));
    }

    private static String readClipboard() {
        try {
            return (String) Toolkit.getDefaultToolkit().getSystemClipboard().getData(DataFlavor.stringFlavor);
        } catch (Exception exception) {
            return null;
        }
    }
}
