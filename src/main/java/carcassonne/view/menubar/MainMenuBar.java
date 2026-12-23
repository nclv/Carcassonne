package carcassonne.view.menubar;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Map;

import javax.swing.ButtonGroup;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JRadioButtonMenuItem;
import javax.swing.filechooser.FileNameExtensionFilter;

import carcassonne.control.ControllerFacade;
import carcassonne.settings.GameSettings;
import carcassonne.util.Messages;
import carcassonne.view.main.MainView;
import carcassonne.view.tertiary.GridSizeDialog;
import carcassonne.view.tertiary.PlayerSettingsView;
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
    private static final String GAME = Messages.get("menu.game");
    private static final String LARGE_SPACE = "          ";
    private static final String NEW_ROUND = Messages.get("menu.newRound");
    private static final String OPTIONS = Messages.get("menu.options");
    private static final String PLAYER_SETTINGS = Messages.get("menu.playerSettings");
    private static final String RECORD_DESCRIPTION = Messages.get("record.description");
    private static final String RECORD_EXTENSION = "replay";
    private static final String REPLAY_RECORD = Messages.get("menu.replayRecord");
    private static final String SAVE_RECORD = Messages.get("menu.saveRecord");
    private static final String VIEW = Messages.get("menu.view");
    private static final String TEXT_SIZE = Messages.get("menu.textSize");
    private static final String TEXT_SIZE_RESTART = Messages.get("menu.textSize.restart");
    private static final String LANGUAGE = Messages.get("menu.language");
    private static final String LANGUAGE_RESTART = Messages.get("menu.language.restart");
    private static final String LANGUAGE_SYSTEM = Messages.get("menu.language.system");
    private static final String ABOUT = Messages.get("menu.about");

    // STATE:
    private final ControllerFacade controller;
    private JMenuItem itemAbortRound;
    private JMenuItem itemNewRound;
    private final MainView mainView;
    private final Scoreboard scoreboard;
    private final GameSettings settings;
    private ZoomSlider slider;
    private final TileDistributionView tileDistributionUI;
    private final PlayerSettingsView playerView;

    /**
     * Simple constructor creating the menu bar.
     * @param controller sets the connection to game the controller.
     * @param mainView is the main view instance.
     */
    public MainMenuBar(ControllerFacade controller, MainView mainView) {
        this.controller = controller;
        this.mainView = mainView;
        settings = controller.getSettings();
        scoreboard = new Scoreboard(settings, mainView);
        tileDistributionUI = new TileDistributionView(settings);
        playerView = new PlayerSettingsView(settings, scoreboard);
        buildGameMenu();
        buildOptionsMenu();
        buildViewMenu();
        add(new JLabel(LARGE_SPACE));
        add(scoreboard);
    }

    /**
     * Enables the start button and disables the abort button.
     */
    public void enableStart() {
        itemNewRound.setEnabled(true);
        itemAbortRound.setEnabled(false);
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
        JMenuItem itemAbout = new JMenuItem(ABOUT);
        itemAbortRound.setEnabled(false);
        itemAbout.addActionListener(_ -> GameMessage.showGameInfo());
        itemNewRound.addActionListener(new NewRoundListener(controller, itemNewRound, itemAbortRound));
        itemAbortRound.addActionListener(new AbortRoundListener(controller, itemNewRound, itemAbortRound));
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
        menuGame.addSeparator();
        menuGame.add(itemAbout);
        add(menuGame);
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
        add(menuOptions);
    }

    private void buildViewMenu() {
        slider = new ZoomSlider(mainView);
        JMenu menuView = new JMenu(VIEW);
        menuView.add(slider.getZoomIn());
        menuView.add(slider);
        menuView.add(slider.getZoomOut());
        menuView.addSeparator();
        menuView.add(buildTextSizeMenu());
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
