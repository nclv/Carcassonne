package carcassonne.control.replay;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.prefs.Preferences;
import java.util.stream.Stream;

/**
 * Saves the record of games with a human player to a local folder, so a game that went wrong can be replayed. The files
 * stay on this computer. Only the newest ones are kept.
 */
public final class GameAutoSave {
    /** The number of saved games that are kept. */
    public static final int KEEP = 20;
    private static final String PREFERENCE_KEY = "autoSaveGames";
    private static final String EXTENSION = ".replay";
    private static final DateTimeFormatter TIMESTAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");
    private final Path directory;
    private final int keep;

    /**
     * Creates the saver.
     * @param directory is the folder for the records, which is created when needed.
     * @param keep is the number of records that are kept, the oldest ones are deleted.
     */
    public GameAutoSave(Path directory, int keep) {
        this.directory = directory;
        this.keep = keep;
    }

    /**
     * Returns the folder that games are saved to by default.
     * @return the folder <code>.carcassonne/games</code> in the home folder of the user.
     */
    public static Path defaultDirectory() {
        return Path.of(System.getProperty("user.home"), ".carcassonne", "games");
    }

    /**
     * Tells whether the user wants games to be saved. It is on unless the user switched it off.
     * @return true if games are saved.
     */
    public static boolean isEnabled() {
        return Preferences.userNodeForPackage(GameAutoSave.class).getBoolean(PREFERENCE_KEY, true);
    }

    /**
     * Stores whether games are saved.
     * @param enabled is true to save games.
     */
    public static void setEnabled(boolean enabled) {
        Preferences.userNodeForPackage(GameAutoSave.class).putBoolean(PREFERENCE_KEY, enabled);
    }

    /**
     * Returns the folder of the records.
     * @return the folder.
     */
    public Path getDirectory() {
        return directory;
    }

    /**
     * Writes a record and deletes the oldest records if there are too many.
     * @param record is the record to save.
     * @param reason is a word for the file name, such as "finished" or "error".
     * @return the file, or null if it could not be written.
     */
    public synchronized Path save(GameRecord record, String reason) {
        try {
            Files.createDirectories(directory);
            String time = LocalDateTime.now().format(TIMESTAMP);
            int number = 0;
            Path file = directory.resolve("%s-%02d-%s%s".formatted(time, number, reason, EXTENSION)); // the numbers keep the time order
            while (Files.exists(file)) {
                number++;
                file = directory.resolve("%s-%02d-%s%s".formatted(time, number, reason, EXTENSION));
            }
            Files.writeString(file, record.toText(), StandardCharsets.UTF_8);
            prune();
            return file;
        } catch (IOException exception) {
            System.err.println("The game could not be saved: " + exception.getMessage());
            return null;
        }
    }

    private void prune() throws IOException {
        List<Path> files;
        try (Stream<Path> stream = Files.list(directory)) {
            files = stream.filter(it -> it.getFileName().toString().endsWith(EXTENSION)).sorted().toList(); // the names start with the time
        }
        for (int index = 0; index < files.size() - keep; index++) {
            Files.deleteIfExists(files.get(index));
        }
    }
}
