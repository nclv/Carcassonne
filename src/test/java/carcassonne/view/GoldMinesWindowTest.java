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
import javax.swing.JOptionPane;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.condition.DisabledIf;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import carcassonne.control.replay.GameRecord;
import carcassonne.control.state.StateExposingStateMachine;
import carcassonne.control.state.StatePlacing;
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
 * Plays a game of The Gold Mines in the window of the real application and saves pictures of the board and the game
 * statistics. The game is a game of two computer players that stops at a position where ingots lie on the board and
 * players have collected some; the real application replays it through the Game menu, which is how a player would load
 * a saved game. It needs a screen and drives the application of the whole JVM, so run it alone, for example with
 * {@code -Dtest=GoldMinesWindowTest}. It only runs when {@code CARCASSONNE_SHOT_DIR} is set, to the folder for the
 * pictures. {@code CARCASSONNE_SHOT_LANGUAGE} (en or fr) and {@code CARCASSONNE_SHOT_SCALE} (the text size) choose how
 * the windows look. The language and the text size that it changes are restored afterwards.
 */
@EnabledIfEnvironmentVariable(named = "CARCASSONNE_SHOT_DIR", matches = ".+")
@DisabledIf("isHeadless")
class GoldMinesWindowTest {
    private static final String SHOT_DIRECTORY = System.getenv("CARCASSONNE_SHOT_DIR");
    private static final String LANGUAGE = System.getenv().getOrDefault("CARCASSONNE_SHOT_LANGUAGE", "en");
    private static final double SCALE = Double.parseDouble(System.getenv().getOrDefault("CARCASSONNE_SHOT_SCALE", "1.0"));
    private static final int GRID = 11;
    private static final int PLAYERS = 2;
    private static final int MAXIMAL_SEED = 80;

    static boolean isHeadless() {
        return GraphicsEnvironment.isHeadless();
    }

    @Test
    @Timeout(value = 3, unit = TimeUnit.MINUTES)
    @DisplayName("A game with gold ingots is shown on the board and in the scoreboard of the application, and in the statistics")
    void testGoldOnTheBoard() throws Exception {
        double previousScale = TextScale.load();
        String previousLanguage = Messages.loadPreference();
        File directory = new File(SHOT_DIRECTORY);
        directory.mkdirs();
        try {
            TextScale.save(SCALE);
            Messages.savePreference(LANGUAGE);
            GameRecord record = midGameRecord();
            Path file = Files.createTempFile("gold-mines", ".replay");
            Files.writeString(file, record.toText(), StandardCharsets.UTF_8);

            SwingApplication.launch();
            MainView window = await("the main window", () -> mainViews().stream().findFirst().orElse(null));
            window.getController().getSettings().setAIMoveDelay(0);
            Thread replay = new Thread(() -> window.getController().requestReplayGameRecord(file), "replay of the gold game");
            replay.start(); // the message at the end of the game waits for the player, so the call does not return before it is closed
            String suffix = "-" + LANGUAGE + "-" + SCALE;
            JDialog over = await("the message about the end of the game", GoldMinesWindowTest::messageDialog);
            Thread.sleep(500); // lets the board and the scoreboard paint
            shot(window, directory, "gold-board" + suffix);
            onEdt(() -> {
                all(over, JButton.class).get(0).doClick(); // the only button, whatever its text is in the language of the system
                return null;
            });
            JDialog statistics = await("the game statistics", () -> dialogWithButton(Messages.get("statistics.close")));
            Thread.sleep(500);
            shot(statistics, directory, "gold-statistics" + suffix);

            List<List<String>> rows = onEdt(() -> window.getScoreboard().getRows());
            int column = indexOfHeader(rows, Messages.get("scoreboard.gold"));
            assertTrue(column >= 0, "The scoreboard has a column for the gold: " + rows);
            assertTrue(rows.stream().skip(1).anyMatch(it -> Integer.parseInt(it.get(column)) > 0), "A player has collected gold: " + rows);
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

    // the visible dialog of an option pane, which is how the application shows its messages
    private static JDialog messageDialog() {
        for (Window window : Window.getWindows()) {
            if (window instanceof JDialog dialog && dialog.isVisible() && !all(dialog, JOptionPane.class).isEmpty()) {
                return dialog;
            }
        }
        return null;
    }

    // plays games of two computer players until ingots lie on the board and players hold some, and returns the record of
    // the game up to that turn, as if the game was aborted there
    private static GameRecord midGameRecord() {
        for (long seed = 1; seed <= MAXIMAL_SEED; seed++) {
            GameSettings settings = new GameSettings();
            settings.setAIMoveDelay(0);
            settings.setGridWidth(GRID);
            settings.setGridHeight(GRID);
            settings.setTilesPerPlayer(1);
            settings.setTileStackSeed(seed);
            TileDistributionPreset.OFFICIAL_GOLD_MINES.applyTo(settings.getTileDistribution());
            for (int player = 0; player < PLAYERS; player++) {
                settings.setPlayerComputerControlled(true, player);
            }
            StateExposingStateMachine machine = new StateExposingStateMachine(TestUserInterface.create(false),
                    new RuleBasedAI(settings, new Random(seed)), settings, false);
            GameRecord[] found = new GameRecord[1];
            machine.setStateChangeListener(() -> {
                if (found[0] == null && machine.getGrid() != null && machine.getCurrentState() instanceof StatePlacing) {
                    Round round = machine.getRound();
                    int collected = round.getPlayer(0).getGold() + round.getPlayer(1).getGold();
                    if (collected >= 2 && ingotsOnBoard(machine.getGrid()) >= 3 && machine.getTileStack().getSize() < 15) {
                        found[0] = machine.getRecorder().getRecord().orElseThrow();
                    }
                }
            });
            machine.getCurrentState().newRound(PLAYERS);
            if (found[0] != null) {
                return found[0].withResult(List.of(), true);
            }
        }
        return fail("No game with ingots on the board and collected gold in " + MAXIMAL_SEED + " seeds");
    }

    private static int ingotsOnBoard(Grid grid) {
        int ingots = 0;
        for (int x = 0; x < GRID; x++) {
            for (int y = 0; y < GRID; y++) {
                if (grid.getSpot(x, y).isOccupied()) {
                    ingots += grid.getSpot(x, y).getTile().getGoldIngots();
                }
            }
        }
        return ingots;
    }
}
