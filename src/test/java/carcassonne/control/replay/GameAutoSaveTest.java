package carcassonne.control.replay;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import carcassonne.settings.GameSettings;

class GameAutoSaveTest {

    @Test
    @DisplayName("Saved records can be read again and only the newest ones are kept")
    void saveAndPruneTest(@TempDir Path directory) throws IOException {
        GameAutoSave saver = new GameAutoSave(directory.resolve("games"), 3);
        GameRecord record = GameRecord.start(new GameSettings(), 2, 7L);
        Path first = null;
        for (int i = 0; i < 5; i++) {
            Path file = saver.save(record, "finished");
            assertNotNull(file);
            first = first == null ? file : first;
        }
        try (Stream<Path> files = Files.list(directory.resolve("games"))) {
            List<Path> kept = files.sorted().toList();
            assertEquals(3, kept.size());
            assertTrue(!kept.contains(first), "The oldest file is deleted");
            assertEquals(record, GameRecord.parse(Files.readString(kept.getFirst())));
        }
    }
}
