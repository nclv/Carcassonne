package carcassonne.view.tertiary;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.Window;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;

import carcassonne.util.Messages;

/**
 * The window in which a player who joined with an invitation code waits until the host lets them in. The player says
 * the three words to the host, who compares them with the words on the host's screen. Used on the event dispatch thread
 * only.
 */
public final class VerificationDialog {
    private static final int GAP = 10;
    private static final float WORDS_FONT_FACTOR = 1.8f;

    private VerificationDialog() {
        // static use only
    }

    /**
     * Shows the words.
     * @param owner is the window of the game.
     * @param words are the three words to tell the host.
     * @param cancel is called if the player closes the window or cancels, which leaves the game.
     * @return the dialog, which the caller disposes when the host has decided.
     */
    public static JDialog show(Window owner, String words, Runnable cancel) {
        JDialog dialog = new JDialog(owner, Messages.get("net.verify.title"), JDialog.ModalityType.MODELESS);
        JLabel instruction = new JLabel("<html><body style='width: " + new JLabel().getFontMetrics(new JLabel().getFont()).charWidth('n') * 46
                + "px'>" + Messages.get("net.verify.message") + "</body></html>");
        JLabel wordsLabel = new JLabel(words);
        wordsLabel.setFont(wordsLabel.getFont().deriveFont(Font.BOLD, wordsLabel.getFont().getSize2D() * WORDS_FONT_FACTOR));
        wordsLabel.setBorder(BorderFactory.createEmptyBorder(GAP, 0, GAP, 0));
        JButton cancelButton = new JButton(Messages.get("net.verify.cancel"));
        cancelButton.addActionListener(_ -> {
            dialog.dispose();
            cancel.run();
        });
        JPanel text = new JPanel(new GridBagLayout());
        GridBagConstraints cell = new GridBagConstraints();
        cell.gridx = 0;
        cell.anchor = GridBagConstraints.WEST;
        cell.insets = new Insets(2, 0, 2, 0);
        text.add(instruction, cell);
        text.add(wordsLabel, cell);
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, GAP, 0));
        buttons.add(cancelButton);
        JPanel content = new JPanel(new BorderLayout(GAP, GAP));
        content.setBorder(BorderFactory.createEmptyBorder(GAP + 4, GAP + 4, GAP + 4, GAP + 4));
        content.add(text, BorderLayout.CENTER);
        content.add(buttons, BorderLayout.SOUTH);
        dialog.setContentPane(content);
        dialog.setDefaultCloseOperation(JDialog.DO_NOTHING_ON_CLOSE);
        dialog.addWindowListener(new java.awt.event.WindowAdapter() {
            @Override
            public void windowClosing(java.awt.event.WindowEvent event) {
                dialog.dispose();
                cancel.run();
            }
        });
        dialog.pack();
        dialog.setLocationRelativeTo(owner);
        dialog.setVisible(true);
        return dialog;
    }
}
