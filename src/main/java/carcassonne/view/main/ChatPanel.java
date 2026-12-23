package carcassonne.view.main;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Window;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.function.Consumer;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.text.BadLocationException;

import carcassonne.multiplayer.Chat;
import carcassonne.settings.GameSettings;
import carcassonne.util.Messages;

/**
 * The chat of a game with remote players: a list of the messages and a field to write one. It only shows text, never
 * markup. It is hidden unless a game with remote players is going on. The user can drag its top edge to change its
 * height and fold it away, so that only a thin bar is left: the bar counts the messages that arrived meanwhile. Used on
 * the event dispatch thread only.
 */
final class ChatPanel extends JPanel {
    private static final long serialVersionUID = -2741139690318927408L;
    private static final int ROWS = 5;
    private static final int COLUMNS = 40;
    private static final int MAX_LINES = 200;
    private static final int GAP = 4;
    private static final int HANDLE_HEIGHT = 6;
    private static final int MIN_BODY_HEIGHT = 60;
    private static final double MAX_SHARE_OF_WINDOW = 0.6;
    private static final Color UNREAD_COLOR = new Color(0xC62828);

    private final GameSettings settings;
    private final JTextArea log = new JTextArea(ROWS, COLUMNS);
    private final JTextField input = new JTextField(COLUMNS);
    private final JPanel handle = new JPanel();
    private final JPanel body = new JPanel(new BorderLayout(GAP, GAP));
    private final JLabel unreadLabel = new JLabel();
    private final JButton toggle = new JButton();
    private int bodyHeight;
    private int unread;
    private boolean expanded = true;
    private Consumer<String> sender = _ -> {
    };

    ChatPanel(GameSettings settings) {
        super(new BorderLayout());
        this.settings = settings;
        log.setEditable(false);
        log.setLineWrap(true);
        log.setWrapStyleWord(true);
        input.setToolTipText(Messages.get("net.chat.tip"));
        input.addActionListener(_ -> send());
        body.add(new JScrollPane(log), BorderLayout.CENTER);
        body.add(input, BorderLayout.SOUTH);
        bodyHeight = body.getPreferredSize().height;
        handle.setPreferredSize(new Dimension(0, HANDLE_HEIGHT));
        handle.setCursor(Cursor.getPredefinedCursor(Cursor.N_RESIZE_CURSOR));
        handle.setToolTipText(Messages.get("net.chat.resizeTip"));
        handle.setBorder(BorderFactory.createMatteBorder(1, 0, 0, 0, Color.GRAY));
        MouseAdapter resizer = new Resizer();
        handle.addMouseListener(resizer);
        handle.addMouseMotionListener(resizer);
        JLabel title = new JLabel(Messages.get("net.chat.title"));
        title.setFont(title.getFont().deriveFont(Font.BOLD));
        unreadLabel.setFont(unreadLabel.getFont().deriveFont(Font.BOLD));
        unreadLabel.setForeground(UNREAD_COLOR);
        JPanel left = new JPanel(new BorderLayout(GAP * 2, 0));
        left.setOpaque(false);
        left.add(title, BorderLayout.WEST);
        left.add(unreadLabel, BorderLayout.CENTER);
        toggle.addActionListener(_ -> setExpanded(!expanded));
        JPanel header = new JPanel(new BorderLayout(GAP, 0));
        header.setBorder(BorderFactory.createEmptyBorder(GAP / 2, GAP, GAP / 2, GAP));
        header.add(left, BorderLayout.CENTER);
        header.add(toggle, BorderLayout.EAST);
        JPanel top = new JPanel(new BorderLayout());
        top.add(handle, BorderLayout.NORTH);
        top.add(header, BorderLayout.CENTER);
        add(top, BorderLayout.NORTH);
        add(body, BorderLayout.CENTER);
        applyBodyHeight();
        updateHeader();
        setVisible(false);
    }

    /**
     * Shows the chat, opened, and sends what the user writes to a game.
     * @param newSender receives the text that the user wrote.
     */
    void connect(Consumer<String> newSender) {
        sender = newSender;
        log.setText("");
        input.setText("");
        setExpanded(true);
        setVisible(true);
        revalidate();
    }

    /**
     * Hides the chat.
     */
    void disconnect() {
        sender = _ -> {
        };
        setVisible(false);
        revalidate();
    }

    /**
     * Adds a message to the end of the list. If the chat is folded away, it counts as unread.
     * @param from is the number of the player of the seat, {@link Chat#HOST} or {@link Chat#GAME}.
     * @param text is the text of the message.
     */
    void append(int from, String text) {
        String line = switch (from) {
            case Chat.GAME -> "* " + text;
            case Chat.HOST -> settings.getPlayerName(0) + " (" + Messages.get("net.chat.host") + "): " + text; // the host always plays seat 0
            default -> settings.getPlayerName(from) + ": " + text;
        };
        log.append(line + System.lineSeparator());
        trim();
        log.setCaretPosition(log.getDocument().getLength());
        if (!expanded) {
            unread++;
            updateHeader();
        }
    }

    /**
     * Folds the chat away or opens it. Opening it counts all messages as read.
     * @param open is true to show the messages and the field to write.
     */
    void setExpanded(boolean open) {
        expanded = open;
        body.setVisible(open);
        handle.setVisible(open);
        if (open) {
            unread = 0;
        }
        updateHeader();
        revalidate();
        if (open && isShowing()) {
            input.requestFocusInWindow();
        }
    }

    boolean isExpanded() {
        return expanded;
    }

    int unreadCount() {
        return unread;
    }

    private void updateHeader() {
        toggle.setText(Messages.get(expanded ? "net.chat.hide" : "net.chat.show"));
        unreadLabel.setText(unread > 0 ? Messages.format("net.chat.unread", unread) : "");
    }

    private void applyBodyHeight() {
        body.setPreferredSize(new Dimension(body.getPreferredSize().width, bodyHeight));
    }

    private void send() {
        String text = input.getText();
        input.setText("");
        if (!text.isBlank()) {
            sender.accept(text);
        }
    }

    private void trim() {
        try {
            while (log.getLineCount() > MAX_LINES) {
                log.replaceRange("", 0, log.getLineEndOffset(0));
            }
        } catch (BadLocationException exception) {
            log.setText(""); // cannot happen for the first line, but never leave the chat broken
        }
    }

    /** Changes the height of the chat when the user drags its top edge. */
    private final class Resizer extends MouseAdapter {
        private int startY;
        private int startHeight;

        @Override
        public void mousePressed(MouseEvent event) {
            startY = event.getYOnScreen();
            startHeight = bodyHeight;
        }

        @Override
        public void mouseDragged(MouseEvent event) {
            Window window = SwingUtilities.getWindowAncestor(ChatPanel.this);
            int most = window == null ? Integer.MAX_VALUE : (int) (window.getHeight() * MAX_SHARE_OF_WINDOW);
            bodyHeight = Math.max(MIN_BODY_HEIGHT, Math.min(Math.max(MIN_BODY_HEIGHT, most), startHeight + startY - event.getYOnScreen()));
            applyBodyHeight();
            if (getParent() != null) {
                getParent().revalidate();
            }
        }
    }
}
