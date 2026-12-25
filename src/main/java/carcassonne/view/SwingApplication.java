package carcassonne.view;

import java.awt.EventQueue;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.lang.reflect.InvocationTargetException;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import javax.swing.JDialog;
import javax.swing.ToolTipManager;
import javax.swing.UIManager;
import javax.swing.UIManager.LookAndFeelInfo;
import javax.swing.UnsupportedLookAndFeelException;

import carcassonne.control.ControllerFacade;
import carcassonne.control.MainController;
import carcassonne.control.SeatRoutingUserInterface;
import carcassonne.control.replay.GameAutoSave;
import carcassonne.model.tile.TileDistributionPreset;
import carcassonne.multiplayer.crypto.NoiseException;
import carcassonne.multiplayer.relay.JoinedGame;
import carcassonne.multiplayer.relay.RelayApi;
import carcassonne.settings.GameSettings;
import carcassonne.util.Messages;
import carcassonne.view.main.MainView;
import carcassonne.view.menubar.MultiplayerActions;
import carcassonne.view.secondary.MeepleView;
import carcassonne.view.secondary.TileView;
import carcassonne.view.tertiary.JoinGameDialog;
import carcassonne.view.tertiary.VerificationDialog;
import carcassonne.view.util.GameMessage;
import carcassonne.view.util.TextScale;

/**
 * Starts the game with the Swing user interface: configures Swing, creates the game controller, builds the views around
 * it and connects them.
 * @author Timur Saglam
 */
public final class SwingApplication {
    private static final int TOOL_TIP_DISMISS_DELAY_IN_MILLISECONDS = 30000;
    private static final String NIMBUS = "Nimbus";
    private static final String MAC = "Mac";
    private static final String OS_NAME_KEY = "os.name";
    private static final String METAL_PIPELINE_KEY = "sun.java2d.metal";
    private static final String METAL_DISABLED = "false";
    private static final String VENDOR_KEY = "java.vendor";
    private static final String UNKNOWN_VENDOR = "";
    private static final String WINDOW_TITLE_KEY = "net.join.window";

    /**
     * Runtime vendors whose Metal rendering pipeline stalls the user interface on macOS: the AppKit thread blocks in
     * <code>CAMetalLayer nextDrawable</code> while holding the AWT lock, so the event dispatch thread waits. Add a vendor
     * after confirming the stall.
     */
    private static final List<String> RUNTIME_VENDORS_WITH_METAL_STALL = List.of("Oracle Corporation", "Homebrew");

    private final MainView mainView;
    private final SwingUserInterface userInterface;

    private SwingApplication(MainView mainView, SwingUserInterface userInterface) {
        this.mainView = mainView;
        this.userInterface = userInterface;
    }

    /**
     * Configures Swing, creates the game and shows the main window. Must be called before AWT or Swing is initialized.
     */
    public static void launch() {
        Messages.initialize(); // before any class with texts is loaded
        disableMetalOnMac();
        setLookAndFeel();
        TextScale.apply(TextScale.load());
        ToolTipManager.sharedInstance().setDismissDelay(TOOL_TIP_DISMISS_DELAY_IN_MILLISECONDS);
        GameSettings settings = new GameSettings();
        TileDistributionPreset.OFFICIAL.applyTo(settings.getTileDistribution()); // the board game is the default, the other presets are in the tile
                                                                                 // dialog
        settings.addListener(PaintShop::clearCachedImages); // registered first, so views repaint with fresh images
        MainController controller = new MainController(settings);
        SwingMultiplayer multiplayer = new SwingMultiplayer(controller, settings);
        SwingApplication application = create(controller.getLocalSeatsFacade(multiplayer::isRemoteSeat), multiplayer);
        SeatRoutingUserInterface router = new SeatRoutingUserInterface(application.userInterface);
        multiplayer.setRouter(router);
        controller.connect(router);
        controller.enableAutoSave(new GameAutoSave(GameAutoSave.defaultDirectory(), GameAutoSave.KEEP));
        EventQueue.invokeLater(application.mainView::showUI);
    }

    /**
     * Opens the window of a game that a remote player joins with an invitation code or a join code. It has its own
     * settings, which the host's rules and names are set in, and it cannot manage the game. Must be called on the event
     * dispatch thread.
     * @param entry is what the player entered.
     */
    static void openRemoteWindow(JoinGameDialog.Entry entry) {
        GameSettings settings = new GameSettings();
        settings.addListener(PaintShop::clearCachedImages); // registered first, so views repaint with fresh images
        RemoteControls controls = new RemoteControls(settings);
        RemoteWindowActions actions = new RemoteWindowActions();
        SwingApplication application = createOnEventDispatchThread(controls, actions);
        MainView window = application.mainView;
        actions.setWindow(window);
        window.setTitle(Messages.format(WINDOW_TITLE_KEY, Messages.get("net.join.connecting")));
        AtomicBoolean leaving = new AtomicBoolean();
        JoinedGame[] game = new JoinedGame[1];
        JDialog[] verification = new JDialog[1];
        JoinedGame.Listener listener = new JoinedGame.Listener() {
            @Override
            public void joined(int seat) {
                EventQueue.invokeLater(() -> {
                    closeVerification(verification);
                    window.setTitle(Messages.format(WINDOW_TITLE_KEY, Messages.format("net.join.joined", seat + 1)));
                });
            }

            @Override
            public void chat(int sender, String text) {
                EventQueue.invokeLater(() -> window.showChat(sender, text));
            }

            @Override
            public void verification(String words) {
                EventQueue.invokeLater(() -> verification[0] = VerificationDialog.show(window, words, () -> {
                    leaving.set(true);
                    if (game[0] != null) {
                        game[0].leave();
                    }
                    window.dispose();
                }));
            }

            @Override
            public void closed(String reason) {
                EventQueue.invokeLater(() -> {
                    closeVerification(verification);
                    window.setTitle(Messages.format(WINDOW_TITLE_KEY, Messages.get("net.join.ended")));
                    if (!leaving.get() && !application.userInterface.isGameOver()) {
                        GameMessage.showWarning(Messages.format("net.join.closed", reason));
                    }
                });
            }
        };
        if (entry.secureCode() != null) {
            try {
                game[0] = JoinedGame.join(entry.secureCode(), application.userInterface, settings, listener);
            } catch (NoiseException exception) {
                window.dispose();
                GameMessage.showError(Messages.format("net.join.failed", exception.getMessage()));
                return;
            }
            showRemoteWindow(window, controls, game[0], leaving);
            return;
        }
        Thread thread = new Thread(() -> joinWithInvitation(entry, application, settings, listener, game, controls, leaving), "join-invitation");
        thread.setDaemon(true);
        thread.start();
    }

    // finds the game of the invitation code, which takes a moment, and shows the window when the game is found
    private static void joinWithInvitation(JoinGameDialog.Entry entry, SwingApplication application, GameSettings settings,
            JoinedGame.Listener listener, JoinedGame[] game, RemoteControls controls, AtomicBoolean leaving) {
        MainView window = application.mainView;
        try {
            JoinedGame joined = JoinedGame.join(entry.relay(), entry.code(), entry.name(), application.userInterface, settings, listener);
            EventQueue.invokeLater(() -> {
                game[0] = joined;
                showRemoteWindow(window, controls, joined, leaving);
            });
        } catch (RelayApi.RelayException exception) {
            EventQueue.invokeLater(() -> {
                window.dispose();
                GameMessage.showError(Messages.get(switch (exception.kind()) {
                    case NOT_FOUND -> "net.join.error.unknownCode";
                    case BUSY -> "net.join.error.busy";
                    case UNREACHABLE -> "net.join.error.unreachable";
                    default -> "net.join.error.rejected";
                }));
            });
        } catch (NoiseException | IllegalArgumentException exception) {
            EventQueue.invokeLater(() -> {
                window.dispose();
                GameMessage.showError(Messages.format("net.join.failed", exception.getMessage()));
            });
        }
    }

    private static void showRemoteWindow(MainView window, RemoteControls controls, JoinedGame game, AtomicBoolean leaving) {
        controls.connect(game.controls());
        window.startChat(game::say);
        window.addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent event) {
                leaving.set(true);
                game.leave();
            }
        });
        window.showUI();
    }

    private static void closeVerification(JDialog[] verification) {
        if (verification[0] != null) {
            verification[0].dispose();
            verification[0] = null;
        }
    }

    /**
     * Creates the views on the event dispatch thread and waits on the completion of the creation.
     */
    private static SwingApplication create(ControllerFacade controller, MultiplayerActions multiplayer) {
        SwingApplication[] result = new SwingApplication[1];
        try {
            EventQueue.invokeAndWait(() -> result[0] = createOnEventDispatchThread(controller, multiplayer));
        } catch (InvocationTargetException | InterruptedException exception) {
            exception.printStackTrace();
            GameMessage.showError(Messages.format("game.createError", exception.getCause().getMessage()));
            throw new IllegalStateException("Could not create user interface.", exception);
        }
        return result[0];
    }

    private static SwingApplication createOnEventDispatchThread(ControllerFacade controller, MultiplayerActions multiplayer) {
        GameSettings settings = controller.getSettings();
        MainView mainView = new MainView(controller, multiplayer);
        TileView tileView = new TileView(controller, mainView);
        MeepleView meepleView = new MeepleView(controller, mainView);
        GlobalKeyBindingManager keyBindings = new GlobalKeyBindingManager(controller, mainView, tileView);
        mainView.addKeyBindings(keyBindings);
        tileView.addKeyBindings(keyBindings);
        meepleView.addKeyBindings(keyBindings);
        settings.addListener(NotifiableView.onEventDispatchThread(mainView.getScoreboard()));
        settings.addListener(NotifiableView.onEventDispatchThread(mainView));
        settings.addListener(NotifiableView.onEventDispatchThread(meepleView));
        settings.addListener(NotifiableView.onEventDispatchThread(tileView));
        return new SwingApplication(mainView, new SwingUserInterface(mainView, tileView, meepleView));
    }

    /**
     * Switches Java2D to the OpenGL rendering pipeline on macOS for runtimes with a stalling Metal pipeline, unless
     * <code>sun.java2d.metal</code> is set explicitly (e.g. <code>-Dsun.java2d.metal=true</code> to opt out). Must run
     * before AWT or Swing is initialized.
     */
    private static void disableMetalOnMac() {
        if (System.getProperty(OS_NAME_KEY).startsWith(MAC) && System.getProperty(METAL_PIPELINE_KEY) == null
                && RUNTIME_VENDORS_WITH_METAL_STALL.contains(System.getProperty(VENDOR_KEY, UNKNOWN_VENDOR))) {
            System.setProperty(METAL_PIPELINE_KEY, METAL_DISABLED);
        }
    }

    /**
     * Tries to set a custom look and feel if the operating system is not macOS. This ensures an at least somewhat decent
     * user interface on Windows operating systems.
     */
    private static void setLookAndFeel() {
        if (!System.getProperty(OS_NAME_KEY).startsWith(MAC)) {
            for (LookAndFeelInfo lookAndFeel : UIManager.getInstalledLookAndFeels()) {
                if (NIMBUS.equals(lookAndFeel.getName())) {
                    try {
                        UIManager.setLookAndFeel(lookAndFeel.getClassName());
                    } catch (ClassNotFoundException | InstantiationException | IllegalAccessException | UnsupportedLookAndFeelException exception) {
                        GameMessage.showError(Messages.format("game.lookAndFeelError", exception.getMessage()));
                    }
                }
            }
        }
    }
}
