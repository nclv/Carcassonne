package carcassonne.view;

import static carcassonne.testutils.WindowDriver.await;
import static carcassonne.testutils.WindowDriver.click;
import static carcassonne.testutils.WindowDriver.clickButton;
import static carcassonne.testutils.WindowDriver.dialog;
import static carcassonne.testutils.WindowDriver.dialogWithButton;
import static carcassonne.testutils.WindowDriver.mainViews;
import static carcassonne.testutils.WindowDriver.onEdt;
import static carcassonne.testutils.WindowDriver.shot;
import static carcassonne.testutils.WindowDriver.shotPages;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.GraphicsEnvironment;
import java.awt.Window;
import java.io.File;
import java.util.concurrent.TimeUnit;

import javax.swing.JDialog;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.condition.DisabledIf;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import carcassonne.model.tile.Expansion;
import carcassonne.settings.GameSettings;
import carcassonne.util.Messages;
import carcassonne.view.main.MainView;
import carcassonne.view.util.TextScale;

/**
 * Opens the settings windows from the menu of the real application, checks that each one fits on the screen and saves a
 * picture of it: the player settings, the window to customize a player, and the tile distribution without and with all
 * expansions. It needs a screen and drives the application of the whole JVM, so run it alone, for example with
 * {@code -Dtest=SettingsWindowsTest}. It only runs when {@code CARCASSONNE_SHOT_DIR} is set, to the folder for the
 * pictures. {@code CARCASSONNE_SHOT_LANGUAGE} (en or fr) and {@code CARCASSONNE_SHOT_SCALE} (the text size) choose how
 * the windows look. The language and the text size that it changes are restored afterwards.
 */
@EnabledIfEnvironmentVariable(named = "CARCASSONNE_SHOT_DIR", matches = ".+")
@DisabledIf("isHeadless")
class SettingsWindowsTest {
    private static final String SHOT_DIRECTORY = System.getenv("CARCASSONNE_SHOT_DIR");
    private static final String LANGUAGE = System.getenv().getOrDefault("CARCASSONNE_SHOT_LANGUAGE", "en");
    private static final double SCALE = Double.parseDouble(System.getenv().getOrDefault("CARCASSONNE_SHOT_SCALE", "1.0"));
    private static final String SUFFIX = "-" + LANGUAGE + "-" + SCALE;

    static boolean isHeadless() {
        return GraphicsEnvironment.isHeadless();
    }

    @Test
    @Timeout(value = 3, unit = TimeUnit.MINUTES)
    @DisplayName("The player settings, the player customization and the tile distribution open from the menu and fit on the screen")
    void testSettingsWindows() throws Exception {
        double previousScale = TextScale.load();
        String previousLanguage = Messages.loadPreference();
        File directory = new File(SHOT_DIRECTORY);
        try {
            TextScale.save(SCALE);
            Messages.savePreference(LANGUAGE);
            SwingApplication.launch();
            MainView window = await("the main window", () -> mainViews().stream().findFirst().orElse(null));
            GameSettings settings = window.getController().getSettings();

            click(window.getJMenuBar(), Messages.get("menu.playerSettings"));
            JDialog players = await("the player settings", () -> dialog(Messages.get("settings.title")));
            assertFits(players);
            shot(players, directory, "player-settings" + SUFFIX);

            clickButton(players, Messages.get("settings.customize"));
            JDialog customize = await("the player customization", () -> dialogWithButton(Messages.get("player.accept")));
            Thread.sleep(500); // lets the color chooser paint
            assertFits(customize);
            shot(customize, directory, "player-customize" + SUFFIX);
            clickButton(customize, Messages.get("player.accept"));
            await("the customization to close", () -> !customize.isVisible());
            clickButton(players, Messages.get("settings.close"));
            await("the player settings to close", () -> !players.isVisible());

            openDistribution(window, directory, "distribution-base");
            onEdt(() -> {
                for (Expansion expansion : Expansion.values()) {
                    expansion.addTo(settings.getTileDistribution());
                }
                settings.setKingAndRobber(true);
                return null;
            });
            click(window.getJMenuBar(), Messages.get("menu.playerSettings"));
            JDialog playersAgain = await("the player settings again", () -> dialog(Messages.get("settings.title")));
            assertFits(playersAgain);
            shot(playersAgain, directory, "player-settings-expansions" + SUFFIX);
            clickButton(playersAgain, Messages.get("settings.close"));
            await("the player settings to close", () -> !playersAgain.isVisible());
            openDistribution(window, directory, "distribution-expansions");
        } finally {
            for (Window each : Window.getWindows()) {
                each.dispose();
            }
            TextScale.save(previousScale);
            Messages.savePreference(previousLanguage);
        }
    }

    private static void openDistribution(MainView window, File directory, String name) throws Exception {
        click(window.getJMenuBar(), Messages.get("menu.distribution"));
        JDialog distribution = await("the tile distribution", () -> dialog(Messages.get("distribution.title")));
        Thread.sleep(500); // lets the tile images load
        assertFits(distribution);
        shotPages(distribution, directory, name + SUFFIX);
        clickButton(distribution, Messages.get("distribution.accept"));
        await("the tile distribution to close", () -> !distribution.isVisible());
    }

    // the whole window must be on the screen
    private static void assertFits(JDialog dialog) {
        onEdt(() -> {
            var screen = dialog.getGraphicsConfiguration().getBounds();
            assertTrue(screen.contains(dialog.getBounds()), dialog.getTitle() + " is on the screen");
            return null;
        });
    }
}
