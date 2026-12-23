package carcassonne.view.tertiary;

import java.awt.Component;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.HeadlessException;
import java.awt.Insets;
import java.awt.Toolkit;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.UnsupportedFlavorException;
import java.io.IOException;
import java.util.Optional;
import java.util.prefs.Preferences;

import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JTextField;

import carcassonne.multiplayer.Admission;
import carcassonne.multiplayer.relay.DefaultRelay;
import carcassonne.multiplayer.relay.InviteCode;
import carcassonne.multiplayer.relay.JoinCode;
import carcassonne.multiplayer.relay.RelayApi;
import carcassonne.util.Messages;
import carcassonne.view.util.GameMessage;

/**
 * The dialog in which a remote player types the invitation code from the host, or pastes the long secure join code. A
 * code on the clipboard is filled in.
 */
public final class JoinGameDialog {
    /**
     * What the player entered.
     * @param secureCode is the long join code, null if the player entered an invitation code.
     * @param code is the invitation code in its standard form, null if the player entered a long join code.
     * @param relay is the host name of the relay.
     * @param name is the name that the player chose, possibly empty.
     */
    public record Entry(JoinCode secureCode, String code, String relay, String name) {
    }

    private static final String RELAY_PREFERENCE = "relayHost";
    private static final String NAME_PREFERENCE = "playerName";
    private static final String LONG_CODE_PREFIX = "carcassonne1/";
    private static final int CODE_COLUMNS = 36;
    private static final int NAME_COLUMNS = 18;
    private static final int GAP = 6;
    private static final int HELP_WIDTH_CHARACTERS = 46;

    private JoinGameDialog() {
        // static use only
    }

    /**
     * Asks for the code until a valid one is entered or the user cancels.
     * @param parent is the component the dialog belongs to.
     * @return what the player entered, empty if the user cancelled.
     */
    public static Optional<Entry> ask(Component parent) {
        Preferences preferences = Preferences.userNodeForPackage(JoinGameDialog.class);
        JTextField codeField = new JTextField(CODE_COLUMNS);
        JTextField nameField = new JTextField(preferences.get(NAME_PREFERENCE, ""), NAME_COLUMNS);
        String saved = preferences.get(RELAY_PREFERENCE, "");
        JTextField relayField = new JTextField(saved.isEmpty() ? DefaultRelay.get() : saved, CODE_COLUMNS);
        clipboardCode().ifPresent(codeField::setText);
        JPanel panel = new JPanel(new GridBagLayout());
        JLabel message = new JLabel();
        message.setText("<html><body style='width: " + message.getFontMetrics(message.getFont()).charWidth('n') * HELP_WIDTH_CHARACTERS + "px'>"
                + Messages.get("net.join.message") + "</body></html>");
        panel.add(message, cell(0, 0, 2, 0));
        panel.add(new JLabel(Messages.get("net.join.code")), cell(0, 1, 1, 0));
        panel.add(codeField, cell(1, 1, 1, 1));
        panel.add(new JLabel(Messages.get("net.join.name")), cell(0, 2, 1, 0));
        panel.add(nameField, cell(1, 2, 1, 0));
        panel.add(new JLabel(Messages.get("net.join.relay")), cell(0, 3, 1, 0));
        panel.add(relayField, cell(1, 3, 1, 1));
        while (true) {
            int result = JOptionPane.showConfirmDialog(parent, panel, Messages.get("net.join.title"), JOptionPane.OK_CANCEL_OPTION,
                    JOptionPane.PLAIN_MESSAGE);
            if (result != JOptionPane.OK_OPTION) {
                return Optional.empty();
            }
            Optional<Entry> entry = read(codeField.getText(), Admission.cleanName(nameField.getText()), relayField.getText());
            if (entry.isPresent()) {
                preferences.put(NAME_PREFERENCE, entry.get().name());
                if (entry.get().code() != null) {
                    preferences.put(RELAY_PREFERENCE, entry.get().relay());
                }
                return entry;
            }
        }
    }

    // reads what was entered, and tells the user what is wrong
    private static Optional<Entry> read(String text, String name, String relay) {
        String typed = text == null ? "" : text.strip();
        if (typed.startsWith(LONG_CODE_PREFIX)) {
            try {
                JoinCode code = JoinCode.parse(typed);
                return Optional.of(new Entry(code, null, code.host(), name));
            } catch (IllegalArgumentException exception) {
                GameMessage.showWarning(Messages.get("net.join.invalid"));
                return Optional.empty();
            }
        }
        Optional<String> code = InviteCode.parse(typed);
        if (code.isEmpty()) {
            GameMessage.showWarning(Messages.get("net.join.invalid"));
            return Optional.empty();
        }
        try {
            return Optional.of(new Entry(null, code.get(), RelayApi.checkHost(relay), name));
        } catch (IllegalArgumentException exception) {
            GameMessage.showWarning(Messages.get("net.join.invalidRelay"));
            return Optional.empty();
        }
    }

    private static java.awt.GridBagConstraints cell(int x, int y, int width, double weightX) {
        GridBagConstraints cell = new GridBagConstraints();
        cell.gridx = x;
        cell.gridy = y;
        cell.gridwidth = width;
        cell.weightx = weightX;
        cell.anchor = GridBagConstraints.WEST;
        cell.fill = weightX > 0 ? GridBagConstraints.HORIZONTAL : GridBagConstraints.NONE;
        cell.insets = new Insets(GAP / 2, 0, GAP / 2, GAP);
        return cell;
    }

    // the text on the clipboard if it is a valid code, so that pasting is not needed
    private static Optional<String> clipboardCode() {
        try {
            String text = ((String) Toolkit.getDefaultToolkit().getSystemClipboard().getData(DataFlavor.stringFlavor)).strip();
            boolean valid = text.startsWith(LONG_CODE_PREFIX) ? JoinCode.parse(text) != null : InviteCode.parse(text).isPresent();
            return valid ? Optional.of(text) : Optional.empty();
        } catch (IllegalArgumentException | IllegalStateException | UnsupportedFlavorException | IOException | HeadlessException exception) {
            return Optional.empty();
        }
    }
}
