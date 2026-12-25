package carcassonne.view;

import static carcassonne.testutils.WindowDriver.all;
import static carcassonne.testutils.WindowDriver.await;
import static carcassonne.testutils.WindowDriver.clickButton;
import static carcassonne.testutils.WindowDriver.dialogWithButton;
import static carcassonne.testutils.WindowDriver.mainViews;
import static carcassonne.testutils.WindowDriver.onEdt;
import static carcassonne.testutils.WindowDriver.shot;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.awt.GraphicsEnvironment;
import java.awt.Window;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Random;
import java.util.concurrent.TimeUnit;

import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.condition.DisabledIf;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import carcassonne.control.replay.GameRecord;
import carcassonne.control.state.StateExposingStateMachine;
import carcassonne.control.state.StatePlacing;
import carcassonne.model.Player;
import carcassonne.model.Round;
import carcassonne.model.ai.RuleBasedAI;
import carcassonne.model.grid.Grid;
import carcassonne.model.tile.TileDistributionPreset;
import carcassonne.settings.GameSettings;
import carcassonne.testutils.TestUserInterface;
import carcassonne.util.Messages;
import carcassonne.view.main.MainView;
import carcassonne.view.util.TextScale;

/**
 * Plays a game of The Tower in the window of the real application and saves pictures of the board and the game
 * statistics. The game is a game of two computer players that stops at a position where towers stand on the board and a
 * player holds a prisoner; the real application replays it through the Game menu, which is how a player would load a
 * saved game. It needs a screen and drives the application of the whole JVM, so run it alone, for example with
 * {@code -Dtest=TowerWindowTest}. It only runs when {@code CARCASSONNE_SHOT_DIR} is set, to the folder for the
 * pictures. {@code CARCASSONNE_SHOT_LANGUAGE} (en or fr) and {@code CARCASSONNE_SHOT_SCALE} (the text size) choose how
 * the windows look. The language and the text size that it changes are restored afterwards.
 */
@EnabledIfEnvironmentVariable(named = "CARCASSONNE_SHOT_DIR", matches = ".+")
@DisabledIf("isHeadless")
class TowerWindowTest {
    private static final String SHOT_DIRECTORY = System.getenv("CARCASSONNE_SHOT_DIR");
    private static final String LANGUAGE = System.getenv().getOrDefault("CARCASSONNE_SHOT_LANGUAGE", "en");
    private static final double SCALE = Double.parseDouble(System.getenv().getOrDefault("CARCASSONNE_SHOT_SCALE", "1.0"));
    private static final int GRID = 13;
    private static final int PLAYERS = 2;
    private static final int MAXIMAL_SEED = 200;

    static boolean isHeadless() {
        return GraphicsEnvironment.isHeadless();
    }

    @Test
    @Timeout(value = 3, unit = TimeUnit.MINUTES)
    @DisplayName("A game with towers is shown on the board and in the scoreboard of the application, with the buy back item in the menu")
    void testTowersOnTheBoard() throws Exception {
        double previousScale = TextScale.load();
        String previousLanguage = Messages.loadPreference();
        File directory = new File(SHOT_DIRECTORY);
        directory.mkdirs();
        try {
            TextScale.save(SCALE);
            Messages.savePreference(LANGUAGE);
            GameRecord record = midGameRecord();
            Path file = Files.createTempFile("tower", ".replay");
            Files.writeString(file, record.toText(), StandardCharsets.UTF_8);

            SwingApplication.launch();
            MainView window = await("the main window", () -> mainViews().stream().findFirst().orElse(null));
            window.getController().getSettings().setAIMoveDelay(0);
            Thread replay = new Thread(() -> window.getController().requestReplayGameRecord(file), "replay of the tower game");
            replay.start(); // the message at the end of the game waits for the player, so the call does not return before it is closed
            String suffix = "-" + LANGUAGE + "-" + SCALE;
            JDialog over = await("the message about the end of the game", TowerWindowTest::messageDialog);
            Thread.sleep(500); // lets the board and the scoreboard paint
            shot(window, directory, "tower-board" + suffix);

            List<List<String>> rows = onEdt(() -> window.getScoreboard().getRows());
            int floors = indexOfHeader(rows, Messages.get("scoreboard.tower"));
            int prisoners = indexOfHeader(rows, Messages.get("scoreboard.col.prisoners"));
            assertTrue(floors >= 0 && prisoners >= 0, "The scoreboard has columns for the floors and the prisoners: " + rows);
            assertTrue(rows.stream().skip(1).allMatch(it -> Integer.parseInt(it.get(floors)) < 10), "Floors were built: " + rows);
            assertTrue(rows.stream().skip(1).anyMatch(it -> !it.get(prisoners).equals("-")), "A player holds a prisoner: " + rows);
            boolean buyBack = onEdt(() -> hasVisibleItem(window.getJMenuBar(), Messages.get("menu.buyBack")));
            assertTrue(buyBack, "The game menu offers to buy back a meeple");
            int[] sizes = onEdt(() -> new int[] {window.getScoreboard().getPanel().getPreferredSize().width, window.getWidth(),
                    window.getScoreboard().getPanel().getHeight(), window.getHeight()});
            assertTrue(sizes[0] <= sizes[1], "The scoreboard fits into the window: " + sizes[0] + " of " + sizes[1]);
            assertTrue(sizes[2] * 5 <= sizes[3], "The scoreboard leaves room for the board: " + sizes[2] + " of " + sizes[3]);

            onEdt(() -> {
                all(over, JButton.class).get(0).doClick(); // the only button, whatever its text is in the language of the system
                return null;
            });
            JDialog statistics = await("the game statistics", () -> dialogWithButton(Messages.get("statistics.close")));
            Thread.sleep(500);
            shot(statistics, directory, "tower-statistics" + suffix);
            clickButton(statistics, Messages.get("statistics.close"));
            replay.join(20_000);
            Files.deleteIfExists(file);
        } finally {
            for (Window each : Window.getWindows()) {
                each.dispose();
            }
            TextScale.save(previousScale);
            Messages.savePreference(previousLanguage);
        }
    }

    private static int indexOfHeader(List<List<String>> rows, String header) {
        return rows.isEmpty() ? -1 : rows.get(0).stream().map(String::toLowerCase).toList().indexOf(header.toLowerCase());
    }

    private static boolean hasVisibleItem(JMenuBar bar, String text) {
        for (int index = 0; index < bar.getMenuCount(); index++) {
            JMenu menu = bar.getMenu(index);
            for (int item = 0; item < menu.getItemCount(); item++) {
                JMenuItem entry = menu.getItem(item);
                if (entry != null && text.equals(entry.getText()) && entry.isVisible()) {
                    return true;
                }
            }
        }
        return false;
    }

    // the visible dialog of an option pane, which is how the application shows its messages
    private static JDialog messageDialog() {
        for (Window window : Window.getWindows()) {
            if (window instanceof JDialog dialog && dialog.isVisible() && !all(dialog, JOptionPane.class).isEmpty()) {
                return dialog;
            }
        }
        return null;
    }

    // plays games of two computer players until towers with several floors stand on the board, a meeple stands on one and
    // a player holds a prisoner, and returns the record of the game up to that turn, as if the game was aborted there
    private static GameRecord midGameRecord() {
        for (long seed = 1; seed <= MAXIMAL_SEED; seed++) {
            GameSettings settings = new GameSettings();
            settings.setAIMoveDelay(0);
            settings.setGridWidth(GRID);
            settings.setGridHeight(GRID);
            settings.setTilesPerPlayer(1);
            settings.setTileStackSeed(seed);
            TileDistributionPreset.OFFICIAL_TOWER.applyTo(settings.getTileDistribution());
            for (int player = 0; player < PLAYERS; player++) {
                settings.setPlayerComputerControlled(true, player);
            }
            StateExposingStateMachine machine = new StateExposingStateMachine(TestUserInterface.create(false),
                    new RuleBasedAI(settings, new Random(seed)), settings, false);
            GameRecord[] found = new GameRecord[1];
            machine.setStateChangeListener(() -> {
                if (found[0] == null && machine.getGrid() != null && machine.getCurrentState() instanceof StatePlacing) {
                    Round round = machine.getRound();
                    int prisoners = 0;
                    for (int seat = 0; seat < PLAYERS; seat++) {
                        Player player = round.getPlayer(seat);
                        prisoners += player.getPrisoners().size();
                    }
                    if (prisoners >= 1 && floorsOnBoard(machine.getGrid()) >= 4 && machine.getTileStack().getSize() < 20) {
                        found[0] = machine.getRecorder().getRecord().orElseThrow();
                    }
                }
            });
            machine.getCurrentState().newRound(PLAYERS);
            if (found[0] != null) {
                return found[0].withResult(List.of(), true);
            }
        }
        return fail("No game with towers and a prisoner in " + MAXIMAL_SEED + " seeds");
    }

    private static int floorsOnBoard(Grid grid) {
        int floors = 0;
        for (int x = 0; x < GRID; x++) {
            for (int y = 0; y < GRID; y++) {
                if (grid.getSpot(x, y).isOccupied()) {
                    floors += grid.getSpot(x, y).getTile().getTowerFloors();
                }
            }
        }
        return floors;
    }
}
