package carcassonne.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import carcassonne.model.ai.Difficulty;
import carcassonne.model.grid.GridDirection;
import carcassonne.model.terrain.TerrainType;
import carcassonne.model.tile.TileDistributionPreset;
import carcassonne.model.tile.TileType;
import carcassonne.settings.PlayerColorPreset;

/**
 * Tests that the English and French texts match and that every text the code asks for exists.
 */
class MessagesTest {
    private static final Pattern PLACEHOLDER = Pattern.compile("%[-#+ 0,(]*\\d*(\\.\\d+)?[a-zA-Z]");

    @AfterEach
    void restoreEnglish() {
        Messages.use(Locale.ROOT);
    }

    @Test
    @DisplayName("French has exactly the keys of English, with the same placeholders")
    void testFrenchMatchesEnglish() throws IOException {
        Properties english = load("Messages.properties");
        Properties french = load("Messages_fr.properties");
        assertEquals(new TreeSet<>(english.stringPropertyNames()), new TreeSet<>(french.stringPropertyNames()));
        for (String key : english.stringPropertyNames()) {
            assertEquals(placeholders(english.getProperty(key)), placeholders(french.getProperty(key)), "Placeholders of " + key);
            assertTrue(!french.getProperty(key).isBlank(), "French text of " + key);
            assertEquals(english.getProperty(key).strip(), english.getProperty(key), "Spaces around the English text of " + key);
            assertEquals(french.getProperty(key).strip(), french.getProperty(key), "Spaces around the French text of " + key);
        }
    }

    @Test
    @DisplayName("Every key the code uses exists")
    void testKeysInCodeExist() throws IOException {
        String sections = String.join("|",
                load("Messages.properties").stringPropertyNames().stream().map(it -> it.substring(0, it.indexOf('.'))).distinct().toList());
        Pattern keyLiteral = Pattern.compile("\"((?:" + sections + ")\\.[A-Za-z0-9_.]*[A-Za-z0-9_])\"");
        List<String> missing = new ArrayList<>();
        int found = 0;
        try (Stream<Path> files = Files.walk(Path.of("src", "main", "java"))) {
            for (Path file : files.filter(it -> it.toString().endsWith(".java")).toList()) {
                Matcher matcher = keyLiteral.matcher(Files.readString(file, StandardCharsets.UTF_8));
                while (matcher.find()) {
                    found++;
                    if (!Messages.has(matcher.group(1))) {
                        missing.add(file.getFileName() + ": " + matcher.group(1));
                    }
                }
            }
        }
        assertEquals(List.of(), missing);
        assertTrue(found > 50, "The scan found only " + found + " keys");
    }

    @Test
    @DisplayName("Every enum constant and tile type has a name")
    void testNamesExist() {
        for (TerrainType terrain : TerrainType.values()) {
            assertTrue(Messages.has("terrain." + terrain.name().toLowerCase(Locale.ROOT)), terrain.name());
        }
        for (GridDirection direction : GridDirection.values()) {
            assertTrue(Messages.has("direction." + direction.name().toLowerCase(Locale.ROOT)), direction.name());
        }
        for (TileType type : TileType.validTiles()) {
            assertTrue(Messages.has("tiletype." + type.name()), type.name());
        }
        for (MinkowskiDistance distance : MinkowskiDistance.values()) {
            assertTrue(!distance.getDescription().isBlank());
        }
        for (Difficulty difficulty : Difficulty.values()) {
            assertTrue(!difficulty.toString().isBlank());
        }
        for (TileDistributionPreset preset : TileDistributionPreset.values()) {
            assertTrue(!preset.getName().isBlank());
        }
        for (PlayerColorPreset preset : PlayerColorPreset.values()) {
            assertTrue(Messages.has("color." + preset.name()), preset.name());
        }
    }

    @Test
    @DisplayName("French locales get French texts, all others English ones")
    void testLanguageChoice() {
        assertEquals("Game", Messages.get("menu.game"));
        Messages.use(Locale.FRENCH);
        assertEquals("Partie", Messages.get("menu.game"));
        assertEquals("ville", Messages.get("terrain.castle").toLowerCase(Locale.ROOT));
        Messages.use(Locale.CANADA_FRENCH);
        assertEquals("Partie", Messages.get("menu.game"));
        Messages.use(Locale.GERMAN);
        assertEquals("Game", Messages.get("menu.game"));
    }

    @Test
    @DisplayName("Placeholders are filled in the chosen language")
    void testFormat() {
        assertEquals("[Bob: 3 points, 7 meeples + M W]", Messages.format("scoreboard.player", "Bob", 3, 7, " + M W"));
        Messages.use(Locale.FRENCH);
        assertEquals("[Bob : 3 points, 7 partisans]", Messages.format("scoreboard.player", "Bob", 3, 7, ""));
        assertEquals("0,5 s", Messages.format("settings.moveDelay.format", 0.5));
    }

    private static Properties load(String name) throws IOException {
        Properties properties = new Properties();
        try (InputStream stream = Messages.class.getResourceAsStream(name)) {
            properties.load(new InputStreamReader(stream, StandardCharsets.UTF_8));
        }
        return properties;
    }

    private static List<String> placeholders(String text) {
        Matcher matcher = PLACEHOLDER.matcher(text);
        List<String> found = new ArrayList<>();
        while (matcher.find()) {
            found.add(matcher.group());
        }
        return found;
    }
}
