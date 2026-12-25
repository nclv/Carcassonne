package carcassonne.view.menubar;

import java.awt.event.KeyEvent;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import javax.swing.ButtonGroup;
import javax.swing.JCheckBoxMenuItem;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JRadioButtonMenuItem;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.filechooser.FileNameExtensionFilter;

import carcassonne.control.ControllerFacade;
import carcassonne.control.replay.GameAutoSave;
import carcassonne.model.Player;
import carcassonne.model.Tower;
import carcassonne.settings.GameSettings;
import carcassonne.util.Messages;
import carcassonne.view.image.TileArt;
import carcassonne.view.main.MainView;
import carcassonne.view.main.ZoomMode;
import carcassonne.view.tertiary.GridSizeDialog;
import carcassonne.view.tertiary.PlayerSettingsView;
import carcassonne.view.tertiary.RulesDialog;
import carcassonne.view.tertiary.TileDistributionView;
import carcassonne.view.util.GameMessage;
import carcassonne.view.util.TextScale;

/**
 * The menu bar for the main view.
 * @author Timur Saglam
 */
public class MainMenuBar extends JMenuBar {
    // ID:
    private static final long serialVersionUID = -599734693130415390L;

    // TEXT:
    private static final String DISTRIBUTION = Messages.get("menu.distribution");
    private static final String GRID_SIZE = Messages.get("menu.gridSize");
    private static final String ABORT = Messages.get("menu.abort");
    private static final String BUY_BACK = Messages.get("menu.buyBack");
    private static final String GAME = Messages.get("menu.game");
    private static final String LARGE_SPACE = "          ";
    private static final String NEW_ROUND = Messages.get("menu.newRound");
    private static final String OPTIONS = Messages.get("menu.options");
    private static final String PLAYER_SETTINGS = Messages.get("menu.playerSettings");
    private static final String RECORD_DESCRIPTION = Messages.get("record.description");
    private static final String RECORD_EXTENSION = "replay";
    private static final String REPLAY_RECORD = Messages.get("menu.replayRecord");
    private static final String SAVE_RECORD = Messages.get("menu.saveRecord");
    private static final String AUTO_SAVE = Messages.get("menu.autoSave");
    private static final String VIEW = Messages.get("menu.view");
    private static final String TEXT_SIZE = Messages.get("menu.textSize");
    private static final String TILE_ART = Messages.get("menu.tileArt");
    private static final String TEXT_SIZE_RESTART = Messages.get("menu.textSize.restart");
    private static final String LANGUAGE = Messages.get("menu.language");
    private static final String LANGUAGE_RESTART = Messages.get("menu.language.restart");
    private static final String LANGUAGE_SYSTEM = Messages.get("menu.language.system");
    private static final String ABOUT = Messages.get("menu.about");
    private static final String HELP = Messages.get("menu.help");
    private static final String RULES = Messages.get("menu.rules");
    private static final String MULTIPLAYER = Messages.get("menu.multiplayer");
    private static final String HOST = Messages.get("menu.host");
    private static final String JOIN = Messages.get("menu.join");
    private static final String LEAVE = Messages.get("menu.leave");

    // STATE:
    private final ControllerFacade controller;
    private final MultiplayerActions multiplayer;
    private JMenuItem itemAbortRound;
    private JMenuItem itemBuyBack;
    private JMenuItem itemNewRound;
    private final MainView mainView;
    private final Scoreboard scoreboard;
    private final GameSettings settings;
    private ZoomSlider slider;
    private final TileDistributionView tileDistributionUI;
    private final PlayerSettingsView playerView;
    private RulesDialog rulesDialog;

    /**
     * Simple constructor creating the menu bar.
     * @param controller sets the connection to game the controller.
     * @param mainView is the main view instance.
     * @param multiplayer tells what the multiplayer menu does, and whether this is the window of a remote player, which
     * cannot manage the game.
     */
    public MainMenuBar(ControllerFacade controller, MainView mainView, MultiplayerActions multiplayer) {
        this.controller = controller;
        this.mainView = mainView;
        this.multiplayer = multiplayer;
        settings = controller.getSettings();
        scoreboard = new Scoreboard(settings, mainView);
        tileDistributionUI = new TileDistributionView(settings);
        playerView = new PlayerSettingsView(settings, scoreboard);
        buildGameMenu();
        buildOptionsMenu();
        buildMultiplayerMenu();
        buildViewMenu();
        buildHelpMenu();
        add(new JLabel(LARGE_SPACE));
        add(scoreboard);
    }

    /**
     * Enables the start button and disables the abort button, unless this is the window of a remote player. A round that
     * ends ends the game with the remote players of a host.
     */
    public void enableStart() {
        multiplayer.roundEnded();
        itemNewRound.setEnabled(!multiplayer.isRemotePlayer());
        itemAbortRound.setEnabled(false);
    }

    /**
     * Shows that a round has started, as if it was started with the start button.
     */
    public void roundStarted() {
        itemNewRound.setEnabled(false);
        itemAbortRound.setEnabled(true);
    }

    /**
     * Keeps the round from starting from the menu while the host waits for the remote players, because the round would
     * start without them.
     * @param pending is true while the host sets up a game with remote players.
     */
    public void setHostingPending(boolean pending) {
        itemNewRound.setEnabled(!pending && !itemAbortRound.isEnabled() && !multiplayer.isRemotePlayer());
    }

    /**
     * Grants access to the scoreboard of the menu bar.
     * @return the scoreboard.
     */
    public Scoreboard getScoreboard() {
        return scoreboard;
    }

    /**
     * Grants access to the zoom slider of the menu bar.
     * @return the slider.
     */
    public ZoomSlider getZoomSlider() {
        return slider;
    }

    // adds labels of the scoreboard to the menu bar.
    private void add(Scoreboard scoreboard) {
        for (JLabel label : scoreboard.getLabels()) {
            add(label);
        }
    }

    private void buildGameMenu() {
        itemNewRound = new JMenuItem(NEW_ROUND);
        itemAbortRound = new JMenuItem(ABORT);
        itemAbortRound.setEnabled(false);
        itemNewRound.addActionListener(new NewRoundListener(controller, itemNewRound, itemAbortRound));
        itemAbortRound.addActionListener(new AbortRoundListener(controller, itemNewRound, itemAbortRound));
        itemAbortRound.addActionListener(_ -> multiplayer.roundEnded());
        JMenu menuGame = new JMenu(GAME);
        menuGame.add(itemNewRound);
        menuGame.add(itemAbortRound);
        menuGame.addSeparator();
        JMenuItem itemSaveRecord = new JMenuItem(SAVE_RECORD);
        itemSaveRecord.addActionListener(_ -> saveRecord());
        JMenuItem itemReplayRecord = new JMenuItem(REPLAY_RECORD);
        itemReplayRecord.addActionListener(_ -> replayRecord());
        menuGame.add(itemSaveRecord);
        menuGame.add(itemReplayRecord);
        JCheckBoxMenuItem itemAutoSave = new JCheckBoxMenuItem(AUTO_SAVE, GameAutoSave.isEnabled());
        itemAutoSave.setToolTipText(Messages.format("menu.autoSaveTip", GameAutoSave.defaultDirectory(), GameAutoSave.KEEP));
        itemAutoSave.addActionListener(_ -> GameAutoSave.setEnabled(itemAutoSave.isSelected()));
        menuGame.add(itemAutoSave);
        itemBuyBack = new JMenuItem(BUY_BACK);
        itemBuyBack.setToolTipText(Messages.format("tower.buyBack.tip", Tower.RANSOM));
        itemBuyBack.setVisible(false); // only games with towers have prisoners
        itemBuyBack.addActionListener(_ -> buyBack());
        scoreboard.setTowerListener(itemBuyBack::setVisible);
        menuGame.addSeparator();
        menuGame.add(itemBuyBack);
        if (multiplayer.isRemotePlayer()) { // the host manages the game
            itemNewRound.setEnabled(false);
            itemSaveRecord.setEnabled(false);
            itemReplayRecord.setEnabled(false);
        }
        add(menuGame);
    }

    private void buildHelpMenu() {
        JMenuItem itemRules = new JMenuItem(RULES);
        itemRules.setAccelerator(KeyStroke.getKeyStroke(KeyEvent.VK_F1, 0));
        itemRules.addActionListener(_ -> showRules());
        JMenuItem itemAbout = new JMenuItem(ABOUT);
        itemAbout.addActionListener(_ -> GameMessage.showGameInfo());
        JMenu menuHelp = new JMenu(HELP);
        menuHelp.add(itemRules);
        menuHelp.add(itemAbout);
        add(menuHelp);
    }

    // the active player picks one of the own meeples that others hold, for the ransom
    private void buyBack() {
        Player payer = mainView.getCurrentPlayer();
        List<Tower.Ransom> ransoms = payer == null ? List.of() : scoreboard.ransomsOf(payer);
        if (ransoms.isEmpty()) {
            GameMessage.showMessage(Messages.get("tower.buyBack.none"));
            return;
        }
        String[] options = ransoms.stream().map(it -> Messages.format("tower.buyBack.option",
                Messages.get("piece." + it.kind().name().toLowerCase(Locale.ROOT)), it.jailer().getName())).toArray(String[]::new);
        Object choice = JOptionPane.showInputDialog(this, Messages.format("tower.buyBack.message", payer.getName(), Tower.RANSOM), BUY_BACK,
                JOptionPane.QUESTION_MESSAGE, null, options, options[0]);
        int index = Arrays.asList(options).indexOf(choice);
        if (index >= 0) {
            controller.requestBuyBack(ransoms.get(index).jailer().getNumber(), ransoms.get(index).kind());
        }
    }

    private void showRules() {
        if (rulesDialog == null) {
            rulesDialog = new RulesDialog(SwingUtilities.getWindowAncestor(this), settings);
        }
        rulesDialog.open(this);
    }

    private void saveRecord() {
        JFileChooser chooser = createRecordChooser(SAVE_RECORD);
        if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        Path file = chooser.getSelectedFile().toPath();
        if (!file.getFileName().toString().endsWith('.' + RECORD_EXTENSION)) {
            file = file.resolveSibling(file.getFileName() + "." + RECORD_EXTENSION);
        }
        boolean replace = !Files.exists(file) || JOptionPane.showConfirmDialog(this, Messages.format("record.replace", file.getFileName()),
                SAVE_RECORD, JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION;
        if (replace) {
            controller.requestSaveGameRecord(file);
        }
    }

    private void replayRecord() {
        if (itemAbortRound.isEnabled()) {
            GameMessage.showWarning(Messages.get("game.abortFirstReplay"));
            return;
        }
        JFileChooser chooser = createRecordChooser(REPLAY_RECORD);
        if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            controller.requestReplayGameRecord(chooser.getSelectedFile().toPath());
            itemAbortRound.setEnabled(true);
            itemNewRound.setEnabled(false);
        }
    }

    private static JFileChooser createRecordChooser(String title) {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle(title);
        chooser.setFileFilter(new FileNameExtensionFilter(RECORD_DESCRIPTION, RECORD_EXTENSION));
        return chooser;
    }

    private void buildOptionsMenu() {
        JMenu menuOptions = new JMenu(OPTIONS);
        JMenuItem itemPlayerSettings = new JMenuItem(PLAYER_SETTINGS);
        itemPlayerSettings.addActionListener(_ -> playerView.setVisible(true));
        menuOptions.add(itemPlayerSettings);
        menuOptions.addSeparator();
        JMenuItem itemGridSize = new JMenuItem(GRID_SIZE);
        GridSizeDialog dialog = new GridSizeDialog(settings);
        itemGridSize.addActionListener(_ -> dialog.showDialog());
        menuOptions.add(itemGridSize);
        JMenuItem itemDistribution = new JMenuItem(DISTRIBUTION);
        itemDistribution.addActionListener(_ -> tileDistributionUI.setVisible(true));
        menuOptions.add(itemDistribution);
        if (multiplayer.isRemotePlayer()) { // the settings are those of the host
            itemPlayerSettings.setEnabled(false);
            itemGridSize.setEnabled(false);
            itemDistribution.setEnabled(false);
        }
        add(menuOptions);
    }

    private void buildMultiplayerMenu() {
        JMenu menuMultiplayer = new JMenu(MULTIPLAYER);
        if (multiplayer.isRemotePlayer()) {
            JMenuItem itemLeave = new JMenuItem(LEAVE);
            itemLeave.addActionListener(_ -> multiplayer.leave());
            menuMultiplayer.add(itemLeave);
        } else {
            JMenuItem itemHost = new JMenuItem(HOST);
            itemHost.addActionListener(_ -> multiplayer.host(mainView));
            JMenuItem itemJoin = new JMenuItem(JOIN);
            itemJoin.addActionListener(_ -> multiplayer.join(mainView));
            menuMultiplayer.add(itemHost);
            menuMultiplayer.add(itemJoin);
        }
        add(menuMultiplayer);
    }

    private void buildViewMenu() {
        slider = new ZoomSlider(mainView);
        JMenu menuView = new JMenu(VIEW);
        menuView.add(slider.getZoomIn());
        menuView.add(slider);
        menuView.add(slider.getZoomOut());
        menuView.addSeparator();
        menuView.add(buildTextSizeMenu());
        menuView.add(buildTileArtMenu());
        menuView.add(buildLanguageMenu());
        add(menuView);
    }

    private JMenu buildTextSizeMenu() {
        JMenu menuTextSize = new JMenu(TEXT_SIZE);
        ButtonGroup group = new ButtonGroup();
        double stored = TextScale.load();
        for (Map.Entry<String, Double> choice : TextScale.CHOICES) {
            String label = Messages.get("textSize." + choice.getKey().toLowerCase(Locale.ROOT));
            JRadioButtonMenuItem item = new JRadioButtonMenuItem(label, choice.getValue() == stored);
            item.addActionListener(_ -> {
                TextScale.save(choice.getValue());
                GameMessage.showMessage(TEXT_SIZE_RESTART);
            });
            group.add(item);
            menuTextSize.add(item);
        }
        return menuTextSize;
    }

    private JMenu buildTileArtMenu() {
        JMenu menuTileArt = new JMenu(TILE_ART);
        ButtonGroup group = new ButtonGroup();
        for (TileArt art : TileArt.values()) {
            JRadioButtonMenuItem item = new JRadioButtonMenuItem(Messages.get(art.getNameKey()), art == TileArt.current());
            item.addActionListener(_ -> {
                TileArt.select(art);
                mainView.updateToChangedZoomLevel(ZoomMode.SMOOTH); // draws the tiles on the grid again
            });
            group.add(item);
            menuTileArt.add(item);
        }
        return menuTileArt;
    }

    private JMenu buildLanguageMenu() {
        JMenu menuLanguage = new JMenu(LANGUAGE);
        ButtonGroup group = new ButtonGroup();
        String stored = Messages.loadPreference();
        for (Map.Entry<String, String> language : Messages.LANGUAGES) {
            String label = language.getKey().isEmpty() ? LANGUAGE_SYSTEM : language.getValue();
            JRadioButtonMenuItem item = new JRadioButtonMenuItem(label, language.getKey().equals(stored));
            item.addActionListener(_ -> {
                Messages.savePreference(language.getKey());
                GameMessage.showMessage(LANGUAGE_RESTART);
            });
            group.add(item);
            menuLanguage.add(item);
        }
        return menuLanguage;
    }
}
