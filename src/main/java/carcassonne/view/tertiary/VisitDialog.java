package carcassonne.view.tertiary;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.Locale;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

import carcassonne.multiplayer.relay.Visit;
import carcassonne.util.Messages;
import carcassonne.view.main.MainView;

/**
 * The window in which the host decides about a player who asks to join with an invitation code. The host does not see
 * the three words: the player reads them out and the host types what was heard, and only the same words open the door.
 * Typing is on purpose, a button to click would be pressed without comparing. The words are the same on both screens
 * only if nobody sits between the player and the host. Used on the event dispatch thread only.
 */
final class VisitDialog {
    private static final int GAP = 10;
    private static final int WORDS_COLUMNS = 24;
    private static final int TEXT_WIDTH_CHARACTERS = 46;
    private static final float TITLE_FONT_FACTOR = 1.25f;
    private static final Color MATCH = new Color(0x2E7D32);
    private static final Color NO_MATCH = new Color(0x757575);

    private VisitDialog() {
        // static use only
    }

    /**
     * Shows the request. The window stays until the host decides, or it is closed, which refuses.
     * @param owner is the main window.
     * @param visit is the request.
     * @param seatName is the name of the player of the seat that the invitation is for.
     * @param approved runs when the host lets the player in.
     */
    static void show(MainView owner, Visit visit, String seatName, Runnable approved) {
        JDialog dialog = new JDialog(owner, Messages.get("net.visit.title"), false);
        String who = visit.name().isEmpty() ? Messages.get("net.visit.someone") : visit.name();
        JLabel question = new JLabel(Messages.format("net.visit.message", who, seatName));
        question.putClientProperty("html.disable", Boolean.TRUE); // the name comes from another computer
        question.setFont(question.getFont().deriveFont(Font.BOLD, question.getFont().getSize2D() * TITLE_FONT_FACTOR));
        JLabel instruction = new JLabel(
                "<html><body style='width: " + question.getFontMetrics(new JLabel().getFont()).charWidth('n') * TEXT_WIDTH_CHARACTERS + "px'>"
                        + Messages.get("net.visit.compare") + "</body></html>");
        JTextField typed = new JTextField(WORDS_COLUMNS);
        JLabel verdict = new JLabel(" ");
        JButton allow = new JButton(Messages.get("net.visit.allow"));
        JButton refuse = new JButton(Messages.get("net.visit.refuse"));
        allow.setEnabled(false);
        typed.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent event) {
                check();
            }

            @Override
            public void removeUpdate(DocumentEvent event) {
                check();
            }

            @Override
            public void changedUpdate(DocumentEvent event) {
                check();
            }

            private void check() {
                boolean same = normalize(typed.getText()).equals(visit.words());
                allow.setEnabled(same);
                verdict.setText(same ? Messages.get("net.visit.same") : " ");
                verdict.setForeground(same ? MATCH : NO_MATCH);
            }
        });
        allow.addActionListener(_ -> {
            approved.run();
            visit.approve();
            dialog.dispose();
        });
        refuse.addActionListener(_ -> {
            visit.reject();
            dialog.dispose();
        });
        typed.addActionListener(_ -> {
            if (allow.isEnabled()) {
                allow.doClick();
            }
        });
        JPanel text = new JPanel(new GridBagLayout());
        GridBagConstraints cell = new GridBagConstraints();
        cell.gridx = 0;
        cell.anchor = GridBagConstraints.WEST;
        cell.insets = new Insets(3, 0, 3, 0);
        text.add(question, cell);
        text.add(instruction, cell);
        text.add(typed, cell);
        text.add(verdict, cell);
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, GAP, 0));
        buttons.add(allow);
        buttons.add(refuse);
        JPanel content = new JPanel(new BorderLayout(GAP, GAP));
        content.setBorder(BorderFactory.createEmptyBorder(GAP + 6, GAP + 6, GAP + 6, GAP + 6));
        content.add(text, BorderLayout.CENTER);
        content.add(buttons, BorderLayout.SOUTH);
        dialog.setContentPane(content);
        dialog.setDefaultCloseOperation(JDialog.DO_NOTHING_ON_CLOSE);
        dialog.addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent event) {
                visit.reject();
                dialog.dispose();
            }
        });
        dialog.pack();
        dialog.setLocationRelativeTo(owner);
        SwingUtilities.invokeLater(() -> {
            dialog.setVisible(true);
            dialog.toFront();
            typed.requestFocusInWindow();
        });
    }

    // what was typed, in the form of Visit.words(): lowercase words separated by one space
    static String normalize(String text) {
        return String.join(" ", text.strip().toLowerCase(Locale.ROOT).split("[^a-z]+"));
    }
}
