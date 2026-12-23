package carcassonne.control;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import carcassonne.settings.GameSettings;
import carcassonne.testutils.TestUserInterface;

/**
 * Tests saving a game record and replaying it through the game controller, which is what the menu of the Swing user
 * interface does.
 */
class ReplayThroughControllerTest {
    private static final int GRID = 9;

    @TempDir
    Path folder;

    @Test
    @DisplayName("A saved game is replayed with the rules of the record and the settings are restored")
    void testSaveAndReplay() throws IOException {
        GameSettings settings = computerGameSettings(3);
        MainController controller = new MainController(settings);
        controller.connect(TestUserInterface.create(false));
        controller.requestNewRound();
        Path file = folder.resolve("game.replay");
        controller.requestSaveGameRecord(file);
        String original = Files.readString(file);
        assertTrue(original.startsWith("carcassonne-replay 1"));

        settings.setGridWidth(GRID + 2);
        settings.setGridHeight(GRID + 2);
        settings.setNumberOfPlayers(2);
        settings.setTileStackSeed(null);
        settings.setAllowEnclaves(false);
        settings.setPlayerComputerControlled(false, 0);
        controller.requestReplayGameRecord(file);

        Path replayed = folder.resolve("replayed.replay");
        controller.requestSaveGameRecord(replayed);
        assertEquals(original, Files.readString(replayed));
        assertEquals(GRID + 2, settings.getGridWidth());
        assertEquals(2, settings.getNumberOfPlayers());
        assertTrue(settings.getTileStackSeed().isEmpty());
        assertFalse(settings.isAllowingEnclaves());
        assertFalse(settings.isPlayerComputerControlled(0));
    }

    @Test
    @DisplayName("A replay is refused while a game is running")
    void testReplayDuringGame() throws IOException {
        GameSettings settings = computerGameSettings(2);
        MainController controller = new MainController(settings);
        controller.connect(TestUserInterface.create(false));
        controller.requestNewRound();
        Path file = folder.resolve("game.replay");
        controller.requestSaveGameRecord(file);

        List<MessageType> messages = new ArrayList<>();
        GameSettings humanSettings = computerGameSettings(2);
        humanSettings.setPlayerComputerControlled(false, 0); // the game waits for the human
        MainController running = new MainController(humanSettings);
        running.connect(messageRecorder(messages));
        running.requestNewRound();
        running.requestReplayGameRecord(file);
        assertEquals(List.of(MessageType.WARNING), messages);
        assertEquals(GRID, humanSettings.getGridWidth());
    }

    @Test
    @DisplayName("Problems with the file are reported to the user")
    void testProblems() throws IOException {
        List<MessageType> messages = new ArrayList<>();
        MainController controller = new MainController(computerGameSettings(2));
        controller.connect(messageRecorder(messages));
        Path file = folder.resolve("nothing.replay");
        controller.requestSaveGameRecord(file);
        assertFalse(Files.exists(file), "There is no game to save yet");
        Path invalid = folder.resolve("invalid.replay");
        Files.writeString(invalid, "this is not a game record");
        controller.requestReplayGameRecord(invalid);
        controller.requestReplayGameRecord(folder.resolve("missing.replay"));
        assertEquals(List.of(MessageType.INFO, MessageType.ERROR, MessageType.ERROR), messages);
    }

    private static GameSettings computerGameSettings(int players) {
        GameSettings settings = new GameSettings();
        settings.setAIMoveDelay(0);
        settings.setGridWidth(GRID);
        settings.setGridHeight(GRID);
        settings.setNumberOfPlayers(players);
        settings.setTileStackSeed(21L);
        for (int player = 0; player < players; player++) {
            settings.setPlayerComputerControlled(true, player);
        }
        return settings;
    }

    private static GameUserInterface messageRecorder(List<MessageType> messages) {
        return (GameUserInterface) Proxy.newProxyInstance(GameUserInterface.class.getClassLoader(), new Class<?>[] {GameUserInterface.class},
                (_, method, arguments) -> {
                    if (method.getName().equals("showMessage")) {
                        messages.add((MessageType) arguments[0]);
                    }
                    return null; // all other methods return void
                });
    }
}
