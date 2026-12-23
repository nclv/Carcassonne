package carcassonne.view.tertiary;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.prefs.Preferences;

import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

import carcassonne.multiplayer.Admission;
import carcassonne.multiplayer.relay.DefaultRelay;
import carcassonne.multiplayer.relay.HostedGame;
import carcassonne.multiplayer.relay.RelayApi;
import carcassonne.multiplayer.relay.Visit;
import carcassonne.settings.GameSettings;
import carcassonne.util.Messages;
import carcassonne.view.main.MainView;
import carcassonne.view.util.GameMessage;

/**
 * The dialog in which the host sets up a game with remote players: choose the players, connect to the relay, give every
 * remote player their invitation code, let them in when they ask, and start the game. The dialog stays alive while the
 * game runs, so the host can open it again. It is used on the event dispatch thread only; the events from the network
 * are moved there, and the calls to the relay run in the background.
 */
public final class HostGameDialog extends JDialog {
    private static final long serialVersionUID = 4721954480618702501L;

    /** Opens a game on a relay. The implementation connects the game of the window to it. */
    @FunctionalInterface
    public interface Opener {
        /**
         * Opens the game. Asking the relay takes a moment, so this is called in the background.
         * @param relayHost is the host name of the relay.
         * @param accessKey is the access key of a relay that asks for one, otherwise empty.
         * @param listener is told how the game goes, from threads of the network.
         * @return the game.
         * @throws RelayApi.RelayException if the relay could not be reached or refused.
         * @throws IllegalArgumentException if the relay address is not valid.
         */
        HostedGame open(String relayHost, String accessKey, HostedGame.Listener listener) throws RelayApi.RelayException;
    }

    private static final String RELAY_PREFERENCE = "relayHost";
    private static final String KEY_PREFERENCE = "relayAccessKey";
    private static final String NAME_PREFERENCE = "playerName"; // shared with the join window
    private static final int NAME_COLUMNS = 18;
    private static final int RELAY_COLUMNS = 30;
    private static final int KEY_COLUMNS = 30;
    private static final int GAP = 8;
    private static final int POLL_MILLISECONDS = 150;
    private static final long CONNECT_LIMIT_NANOS = Duration.ofSeconds(15).toNanos();
    private static final Duration PAUSE_BEFORE_CLOSING = Duration.ofMillis(800);
    private static final float CODE_FONT_FACTOR = 1.7f;
    private static final int HELP_WIDTH_CHARACTERS = 44;

    private final MainView window;
    private final GameSettings settings;
    private final Opener opener;
    private final JTextField nameField = new JTextField(NAME_COLUMNS);
    private final JTextField relayField = new JTextField(RELAY_COLUMNS);
    private final JCheckBox needKeyBox = new JCheckBox(Messages.get("net.host.needKey"));
    private final JPasswordField keyField = new JPasswordField(KEY_COLUMNS);
    private final JCheckBox rememberBox = new JCheckBox(Messages.get("net.host.remember"));
    private final JPanel keyPanel = new JPanel(new GridBagLayout());
    private final JPanel seatChoice = new JPanel();
    private final JPanel playersPanel = new JPanel(new BorderLayout(GAP, GAP));
    private final JPanel cardList = new JPanel();
    private final JPanel invitationsPanel = new JPanel(new BorderLayout());
    private final JLabel status = new JLabel(" ");
    private final JButton connectButton = new JButton(Messages.get("net.host.connect"));
    private final JButton startButton = new JButton(Messages.get("net.host.start"));
    private final JButton stopButton = new JButton(Messages.get("net.host.stop"));
    private final Map<Integer, JCheckBox> boxes = new TreeMap<>();
    private final Map<Integer, SeatCard> cards = new HashMap<>();
    private final List<Integer> seats = new ArrayList<>();
    private HostedGame game;
    private boolean started;
    private Timer poll;
    private long connectingSince;

    /**
     * Creates the dialog.
     * @param window is the main window of the host.
     * @param settings are the settings of the game of the host.
     * @param opener opens the game on the relay.
     */
    public HostGameDialog(MainView window, GameSettings settings, Opener opener) {
        super(window, Messages.get("net.host.title"), false);
        this.window = window;
        this.settings = settings;
        this.opener = opener;
        String saved = Preferences.userNodeForPackage(HostGameDialog.class).get(RELAY_PREFERENCE, "");
        relayField.setText(saved.isEmpty() ? DefaultRelay.get() : saved);
        keyField.setToolTipText(Messages.get("net.host.keyTip"));
        rememberBox.setToolTipText(Messages.get("net.host.rememberTip"));
        needKeyBox.setSelected(!storedKey().isEmpty());
        rememberBox.setSelected(!storedKey().isEmpty());
        needKeyBox.addActionListener(_ -> showKeyFields());
        connectButton.addActionListener(_ -> connect());
        startButton.addActionListener(_ -> start());
        stopButton.addActionListener(_ -> endHosting());
        seatChoice.setLayout(new BoxLayout(seatChoice, BoxLayout.Y_AXIS));
        cardList.setLayout(new BoxLayout(cardList, BoxLayout.Y_AXIS));
        buildKeyPanel();
        JPanel content = new JPanel(new BorderLayout(GAP, GAP));
        content.setBorder(BorderFactory.createEmptyBorder(GAP + 4, GAP + 4, GAP + 4, GAP + 4));
        content.add(buildForm(), BorderLayout.NORTH);
        content.add(buildMiddle(), BorderLayout.CENTER);
        content.add(buildBottom(), BorderLayout.SOUTH);
        setContentPane(content);
        showIdle();
    }

    /**
     * Shows the dialog, with the state of the game that is being hosted, if there is one.
     */
    public void showDialog() {
        if (game == null) {
            showIdle();
        }
        pack();
        setLocationRelativeTo(window);
        setVisible(true);
    }

    /**
     * Tells whether a game with remote players is being hosted.
     * @return true from connecting until the game ends.
     */
    public boolean isHosting() {
        return game != null;
    }

    /**
     * Tells that the round has ended or was aborted: the remote players are disconnected after a pause that lets them
     * receive the end of the game.
     */
    public void roundEnded() {
        if (game == null) {
            return;
        }
        game.closeLater(PAUSE_BEFORE_CLOSING);
        game = null;
        started = false;
        stopPolling();
        showIdle();
        window.setHostingPending(false);
        window.endChat();
    }

    // the rows: your name, the relay, and the access key for a relay that wants one
    private JPanel buildForm() {
        JPanel form = new JPanel(new GridBagLayout());
        form.add(new JLabel(Messages.get("net.host.name")), cell(0, 0, 1, 0));
        form.add(nameField, cell(1, 0, 1, 1));
        form.add(new JLabel(Messages.get("net.host.relay")), cell(0, 1, 1, 0));
        form.add(relayField, cell(1, 1, 1, 1));
        form.add(needKeyBox, cell(1, 2, 1, 1));
        form.add(keyPanel, cell(1, 3, 1, 1));
        return form;
    }

    private void buildKeyPanel() {
        keyPanel.add(new JLabel(Messages.get("net.host.key")), cell(0, 0, 1, 0));
        keyPanel.add(keyField, cell(1, 0, 1, 1));
        keyPanel.add(rememberBox, cell(1, 1, 1, 1));
        showKeyFields();
    }

    private void showKeyFields() {
        keyPanel.setVisible(needKeyBox.isSelected());
        if (isShowing()) {
            pack();
        }
    }

    private JPanel buildMiddle() {
        playersPanel.setBorder(BorderFactory.createTitledBorder(Messages.get("net.host.seats")));
        playersPanel.add(seatChoice, BorderLayout.CENTER);
        JPanel connectRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        connectRow.add(connectButton);
        playersPanel.add(connectRow, BorderLayout.SOUTH);
        invitationsPanel.setBorder(BorderFactory.createTitledBorder(Messages.get("net.host.invitations")));
        invitationsPanel.add(cardList, BorderLayout.CENTER);
        JPanel middle = new JPanel();
        middle.setLayout(new BoxLayout(middle, BoxLayout.Y_AXIS));
        playersPanel.setAlignmentX(Component.LEFT_ALIGNMENT);
        invitationsPanel.setAlignmentX(Component.LEFT_ALIGNMENT);
        middle.add(playersPanel);
        middle.add(invitationsPanel);
        return middle;
    }

    private JPanel buildBottom() {
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, GAP, 0));
        buttons.add(startButton);
        buttons.add(stopButton);
        JPanel bottom = new JPanel(new BorderLayout(GAP, GAP));
        bottom.add(status, BorderLayout.CENTER);
        bottom.add(buttons, BorderLayout.EAST);
        return bottom;
    }

    private static GridBagConstraints cell(int x, int y, int width, double weightX) {
        GridBagConstraints cell = new GridBagConstraints();
        cell.gridx = x;
        cell.gridy = y;
        cell.gridwidth = width;
        cell.weightx = weightX;
        cell.anchor = GridBagConstraints.WEST;
        cell.fill = weightX > 0 ? GridBagConstraints.HORIZONTAL : GridBagConstraints.NONE;
        cell.insets = new Insets(3, 0, 3, GAP);
        return cell;
    }

    // the state before connecting: the choice of the remote players and the connect button
    private void showIdle() {
        seatChoice.removeAll();
        cardList.removeAll();
        boxes.clear();
        cards.clear();
        for (int seat = 1; seat < settings.getNumberOfPlayers(); seat++) {
            if (!settings.isPlayerComputerControlled(seat)) {
                JCheckBox box = new JCheckBox(Messages.format("net.host.seat", settings.getPlayerName(seat), seat + 1), true);
                boxes.put(seat, box);
                seatChoice.add(box);
            }
        }
        boolean any = !boxes.isEmpty();
        status.setText(any ? " " : Messages.get("net.host.noSeats"));
        nameField.setText(suggestedName());
        nameField.setEnabled(true);
        relayField.setEnabled(true);
        needKeyBox.setEnabled(true);
        keyField.setEnabled(true);
        rememberBox.setEnabled(true);
        keyField.setText(storedKey());
        invitationsPanel.setVisible(false);
        connectButton.setEnabled(any);
        startButton.setEnabled(false);
        stopButton.setEnabled(false);
        pack();
    }

    private void connect() {
        String relayHost = relayField.getText().trim();
        String accessKey = needKeyBox.isSelected() ? new String(keyField.getPassword()) : "";
        seats.clear();
        boxes.forEach((seat, box) -> {
            if (box.isSelected()) {
                seats.add(seat);
            }
        });
        if (relayHost.isEmpty()) {
            GameMessage.showWarning(Messages.get("net.host.noRelay"));
            return;
        }
        if (needKeyBox.isSelected() && accessKey.isEmpty()) {
            GameMessage.showWarning(Messages.get("net.host.noKey"));
            return;
        }
        if (seats.isEmpty()) {
            GameMessage.showWarning(Messages.get("net.host.noneChosen"));
            return;
        }
        String name = Admission.cleanName(nameField.getText());
        if (!name.isEmpty() && !name.equals(settings.getPlayerName(0))) {
            settings.setPlayerName(name, 0);
        }
        if (!name.isEmpty()) {
            Preferences.userNodeForPackage(HostGameDialog.class).put(NAME_PREFERENCE, name);
        }
        setBusy(Messages.get("net.host.connecting"));
        background("host-connect", () -> {
            try {
                HostedGame opened = opener.open(relayHost, accessKey, new Events());
                SwingUtilities.invokeLater(() -> opened(opened, relayHost, accessKey));
            } catch (IllegalArgumentException exception) {
                SwingUtilities.invokeLater(() -> failed(Messages.format("net.host.invalidRelay", relayHost)));
            } catch (RelayApi.RelayException exception) {
                SwingUtilities.invokeLater(() -> failed(describe(exception)));
            }
        });
    }

    private void setBusy(String message) {
        status.setText(message);
        nameField.setEnabled(false);
        relayField.setEnabled(false);
        needKeyBox.setEnabled(false);
        keyField.setEnabled(false);
        rememberBox.setEnabled(false);
        connectButton.setEnabled(false);
        boxes.values().forEach(box -> box.setEnabled(false));
    }

    private void failed(String message) {
        GameMessage.showWarning(message);
        showIdle();
    }

    private void opened(HostedGame opened, String relayHost, String accessKey) {
        game = opened;
        Preferences preferences = Preferences.userNodeForPackage(HostGameDialog.class);
        preferences.put(RELAY_PREFERENCE, relayHost);
        if (needKeyBox.isSelected() && rememberBox.isSelected()) {
            preferences.put(KEY_PREFERENCE, accessKey);
        } else {
            preferences.remove(KEY_PREFERENCE);
        }
        keyField.setText("");
        window.setHostingPending(true);
        window.startChat(this::sayAsHost);
        stopButton.setEnabled(true);
        connectingSince = System.nanoTime();
        poll = new Timer(POLL_MILLISECONDS, _ -> checkConnected());
        poll.start();
    }

    private void checkConnected() {
        if (game == null) {
            stopPolling();
        } else if (game.isRelayOpen()) {
            stopPolling();
            openSeats(game);
        } else if (System.nanoTime() - connectingSince > CONNECT_LIMIT_NANOS) {
            GameMessage.showWarning(Messages.get("net.host.relayFailed"));
            endHosting();
        }
    }

    // makes the invitations in the background, because each one is registered with the relay
    private void openSeats(HostedGame current) {
        List<Integer> chosen = new ArrayList<>(seats);
        background("host-invitations", () -> {
            Map<Integer, HostedGame.Invitation> made = new TreeMap<>();
            try {
                for (int seat : chosen) {
                    made.put(seat, current.invite(seat));
                }
            } catch (RelayApi.RelayException | IllegalStateException exception) {
                String message = exception instanceof RelayApi.RelayException relay ? describe(relay) : exception.getMessage();
                SwingUtilities.invokeLater(() -> {
                    if (game == current) {
                        GameMessage.showWarning(message);
                        endHosting();
                    }
                });
                return;
            }
            SwingUtilities.invokeLater(() -> {
                if (game == current) {
                    made.forEach(this::addInvitation);
                    status.setText(Messages.get("net.host.connected"));
                    invitationsPanel.setVisible(true);
                    pack();
                }
            });
        });
    }

    private void addInvitation(int seat, HostedGame.Invitation invitation) {
        SeatCard card = cards.get(seat);
        if (card == null) {
            card = new SeatCard(seat);
            cards.put(seat, card);
            cardList.add(card);
        }
        card.show(invitation);
    }

    private void start() {
        for (int seat : seats) {
            if (seat >= settings.getNumberOfPlayers() || settings.isPlayerComputerControlled(seat)) {
                GameMessage.showWarning(Messages.get("net.host.wrongNumber"));
                return;
            }
        }
        try {
            game.startGame();
        } catch (IllegalStateException exception) {
            GameMessage.showWarning(Messages.get("net.host.notReady"));
            return;
        }
        started = true;
        window.roundStartedByHost();
        setVisible(false);
    }

    // ends the game with the remote players at once
    private void endHosting() {
        if (game != null) {
            game.close();
            game = null;
        }
        started = false;
        stopPolling();
        showIdle();
        window.setHostingPending(false);
        window.endChat();
    }

    private static String storedKey() {
        return Preferences.userNodeForPackage(HostGameDialog.class).get(KEY_PREFERENCE, "");
    }

    // a name that was chosen already stays; the placeholder name of the first player is replaced by the last name used
    // here, or
    // by the name of the system user, which the host can change before connecting
    private String suggestedName() {
        String current = settings.getPlayerName(0);
        if (!current.equals(Messages.get("player.name.0"))) {
            return current;
        }
        String remembered = Admission.cleanName(Preferences.userNodeForPackage(HostGameDialog.class).get(NAME_PREFERENCE, ""));
        if (!remembered.isEmpty()) {
            return remembered;
        }
        String system = Admission.cleanName(System.getProperty("user.name", ""));
        return system.isEmpty() ? current : system;
    }

    private void sayAsHost(String text) {
        HostedGame current = game;
        if (current != null) {
            current.say(text);
        }
    }

    private void stopPolling() {
        if (poll != null) {
            poll.stop();
            poll = null;
        }
    }

    private static void background(String name, Runnable task) {
        Thread thread = new Thread(task, name);
        thread.setDaemon(true);
        thread.start();
    }

    private static String describe(RelayApi.RelayException exception) {
        return switch (exception.kind()) {
            case UNREACHABLE -> Messages.get("net.host.error.unreachable");
            case KEY_REQUIRED -> Messages.get("net.host.error.keyRequired");
            case BUSY -> Messages.get("net.host.error.busy");
            default -> Messages.get("net.host.error.rejected");
        };
    }

    private void seatJoined(int seat) {
        if (game == null) {
            return;
        }
        SeatCard card = cards.get(seat);
        if (card != null) {
            card.setState(Messages.get("net.host.joinedStatus"));
        }
        startButton.setEnabled(!started && game.isReady());
    }

    private void seatLeft(int seat) {
        HostedGame current = game;
        if (current == null) {
            return;
        }
        SeatCard card = cards.get(seat);
        if (card != null) {
            card.setState(Messages.get("net.host.leftStatus"));
        }
        if (started) {
            return; // the chat tells everybody that the computer plays the seat now, and the invitation works again
        }
        startButton.setEnabled(false);
        background("host-invitation", () -> {
            try {
                HostedGame.Invitation invitation = current.invite(seat); // a seat of a player who left before the start gets a new code
                SwingUtilities.invokeLater(() -> {
                    if (game == current) {
                        addInvitation(seat, invitation);
                        startButton.setEnabled(current.isReady());
                        pack();
                    }
                });
            } catch (RelayApi.RelayException | IllegalStateException exception) {
                SwingUtilities.invokeLater(() -> {
                    if (game == current) {
                        endHosting();
                    }
                });
            }
        });
    }

    private void relayLost() {
        if (game == null) {
            return;
        }
        boolean wasConnecting = poll != null;
        GameMessage.showWarning(Messages.get(wasConnecting ? "net.host.relayFailed" : "net.host.relayLost"));
        endHosting();
    }

    private void visitRequested(Visit visit) {
        if (game == null) {
            visit.reject();
            return;
        }
        String name = Messages.format("net.host.seat", settings.getPlayerName(visit.seat()), visit.seat() + 1);
        VisitDialog.show(window, visit, name, () -> takeName(visit));
    }

    // the player of an invitation code keeps the name that was given, unless another seat has it already
    private void takeName(Visit visit) {
        String name = visit.name();
        if (name.isEmpty()) {
            return;
        }
        for (int seat = 0; seat < settings.getNumberOfPlayers(); seat++) {
            if (seat != visit.seat() && name.equalsIgnoreCase(settings.getPlayerName(seat))) {
                name = name + " " + (visit.seat() + 1);
            }
        }
        settings.setPlayerName(name, visit.seat());
    }

    /** The invitation of one seat: who it is for, the code to say, and the long code that needs no approval. */
    private final class SeatCard extends JPanel {
        private static final long serialVersionUID = 2814430051234776432L;
        private final JLabel state = new JLabel();
        private final JLabel codeLabel = new JLabel();
        private final JTextField secureField = new JTextField(RELAY_COLUMNS);
        private final JPanel securePanel = new JPanel(new FlowLayout(FlowLayout.LEFT, GAP, 0));
        private final JButton copyCode = new JButton(Messages.get("net.host.copy"));
        private final JButton copySecure = new JButton(Messages.get("net.host.copy"));
        private final JButton toggleSecure = new JButton(Messages.get("net.host.secureShow"));

        private SeatCard(int seat) {
            super(new GridBagLayout());
            setBorder(BorderFactory.createEmptyBorder(GAP / 2, GAP / 2, GAP, GAP / 2));
            setAlignmentX(Component.LEFT_ALIGNMENT);
            JLabel title = new JLabel(Messages.format("net.host.seat", settings.getPlayerName(seat), seat + 1));
            title.setFont(title.getFont().deriveFont(Font.BOLD));
            codeLabel.setFont(codeLabel.getFont().deriveFont(Font.BOLD, codeLabel.getFont().getSize2D() * CODE_FONT_FACTOR));
            secureField.setEditable(false);
            securePanel.add(secureField);
            securePanel.add(copySecure);
            securePanel.setVisible(false);
            copyCode.addActionListener(_ -> copy(codeLabel.getText(), copyCode));
            copySecure.addActionListener(_ -> copy(secureField.getText(), copySecure));
            toggleSecure.addActionListener(_ -> toggleSecure());
            add(title, cell(0, 0, 1, 1));
            add(state, cell(1, 0, 1, 0));
            add(codeLabel, cell(0, 1, 1, 1));
            add(copyCode, cell(1, 1, 1, 0));
            add(help(Messages.get("net.host.inviteHelp")), cell(0, 2, 2, 1));
            add(toggleSecure, cell(0, 3, 2, 0));
            add(securePanel, cell(0, 4, 2, 1));
        }

        private void show(HostedGame.Invitation invitation) {
            codeLabel.setText(invitation.code());
            secureField.setText(invitation.secureCode().format());
            secureField.setCaretPosition(0);
            copyCode.setText(Messages.get("net.host.copy"));
            copySecure.setText(Messages.get("net.host.copy"));
            setState(Messages.get("net.host.waiting"));
        }

        private void setState(String text) {
            state.setText(text);
        }

        private void toggleSecure() {
            boolean show = !securePanel.isVisible();
            securePanel.setVisible(show);
            toggleSecure.setText(Messages.get(show ? "net.host.secureHide" : "net.host.secureShow"));
            HostGameDialog.this.pack();
        }

        private JLabel help(String text) {
            JLabel label = new JLabel();
            int width = label.getFontMetrics(label.getFont()).charWidth('n') * HELP_WIDTH_CHARACTERS;
            label.setText("<html><body style='width: " + width + "px'>" + text + "</body></html>");
            return label;
        }

        private static void copy(String text, JButton button) {
            Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(text), null);
            button.setText(Messages.get("net.host.copied"));
        }
    }

    /** Moves the events of the network to the event dispatch thread. */
    private final class Events implements HostedGame.Listener {
        @Override
        public void seatJoined(int seat) {
            SwingUtilities.invokeLater(() -> HostGameDialog.this.seatJoined(seat));
        }

        @Override
        public void seatLeft(int seat, String reason) {
            SwingUtilities.invokeLater(() -> HostGameDialog.this.seatLeft(seat));
        }

        @Override
        public void relayLost() {
            SwingUtilities.invokeLater(HostGameDialog.this::relayLost);
        }

        @Override
        public void chat(int sender, String text) {
            SwingUtilities.invokeLater(() -> window.showChat(sender, text));
        }

        @Override
        public void visitRequested(Visit visit) {
            SwingUtilities.invokeLater(() -> HostGameDialog.this.visitRequested(visit));
        }
    }
}
