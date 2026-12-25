package carcassonne.multiplayer;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.stream.IntStream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import carcassonne.control.ControllerFacade;
import carcassonne.control.GameUserInterface;
import carcassonne.model.Round;
import carcassonne.model.terrain.TerrainType;
import carcassonne.settings.GameSettings;
import carcassonne.testutils.TestUserInterface;

/**
 * Tests the text format and that the decoders survive any input: whatever a sender writes, only a
 * {@link ProtocolException} may come out.
 */
class WireTest {
    private static final List<String> COMMANDS = List.of(Commands.RESET_GRID, Commands.REBUILD_GRID, Commands.SHOW_TILE, Commands.HIGHLIGHT_FREE_SPOT,
            Commands.HIGHLIGHT_PLACEMENT, Commands.RESET_PLACEMENT_HIGHLIGHTS, Commands.SHOW_MEEPLE, Commands.REMOVE_MEEPLE,
            Commands.SHOW_MEEPLE_PREVIEW, Commands.RESET_MEEPLE_PREVIEW, Commands.SET_ACTIVE_PLAYER, Commands.REBUILD_SCOREBOARD,
            Commands.UPDATE_SCORE, Commands.UPDATE_STACK_SIZE, Commands.DISABLE_SCOREBOARD, Commands.SHOW_TILE_SELECTION,
            Commands.UPDATE_TILE_SELECTION, Commands.HIDE_TILE_SELECTION, Commands.SHOW_MEEPLE_SELECTION, Commands.HIDE_MEEPLE_SELECTION,
            Commands.SHOW_GAME_OVER, Commands.CLOSE_GAME_OVER, Commands.SHOW_MESSAGE, Commands.SHOW_GOLD, Commands.SHOW_TOWER, Commands.SHOW_CAPTURE,
            Commands.SHOW_RANSOM, Commands.SHOW_PRISONER, Commands.PLACE_TILE, Commands.SELECT_TILE, Commands.ROTATE_TILE, Commands.PLACE_MEEPLE,
            Commands.PLACE_TOWER, Commands.BUY_BACK, Commands.CHOOSE_CAPTURE, Commands.SKIP, Commands.BATCH);
    private static final List<String> WORDS = List.of("0", "1", "2", "3", "4", "5", "9", "98", "99", "100", "-1", "2147483648", "true", "false", "UP",
            "TILTED_RIGHT", "UPSIDE_DOWN", "TILTED_LEFT", "Null", "Road", "CastleCenter", "RoadCurve", "NORTH", "CENTER", "LEFT", "RIGHT", "INFO",
            "WARNING", "ERROR", "STANDARD", "LARGE", "WAGON", "~", "x", "%41", "%", "%G0", "255", "256", "1000000", "1000001");

    @Test
    @DisplayName("Any text survives the round trip through a line")
    void testRoundTrip() {
        List<String> texts = List.of("", " ", "a b", "100%", "~", "~~", "Zo\u00eb", "\u65e5\u672c\u8a9e", "\ud83d\ude00 smile", "line\nbreak",
                "tab\t", "%41", "a.b-c_d");
        assertEquals(texts, Wire.split(Wire.join(texts)));
        Random random = new Random(1);
        for (int i = 0; i < 2_000; i++) {
            StringBuilder text = new StringBuilder();
            for (int j = random.nextInt(12); j > 0; j--) {
                text.appendCodePoint(random.nextInt(0x3000));
            }
            String original = text.toString();
            assertEquals(List.of(original, "x"), Wire.split(Wire.join(List.of(original, "x"))));
        }
    }

    @Test
    @DisplayName("A line has no characters that need care")
    void testLineIsPlainAscii() {
        String line = Wire.join(List.of("a b", "\u00e9\n", "~", ""));
        assertEquals(true, line.chars().allMatch(it -> it >= ' ' && it < 127), line);
        assertEquals(4, line.split(" ").length, "Only the separators are spaces: " + line);
    }

    @Test
    @DisplayName("Malformed lines are rejected")
    void testMalformed() {
        for (String line : new String[] {"", " ", "a  b", " a", "a ", "%", "a%", "a%4", "a%ZZ", "a\nb", "a\tb", "\u00e9", "a=b", "a,b", "a\u0000b"}) {
            assertThrows(ProtocolException.class, () -> Wire.split(line), "[" + line + "]");
        }
        assertThrows(ProtocolException.class, () -> Wire.split(null));
    }

    @Test
    @DisplayName("The size limits are enforced")
    void testLimits() {
        assertDoesNotThrow(() -> Wire.split("a ".repeat(Wire.MAX_TOKENS - 1) + "a"));
        assertThrows(ProtocolException.class, () -> Wire.split("a ".repeat(Wire.MAX_TOKENS) + "a"));
        assertDoesNotThrow(() -> Wire.split("a".repeat(Wire.MAX_TOKEN_LENGTH)));
        assertThrows(ProtocolException.class, () -> Wire.split("a".repeat(Wire.MAX_TOKEN_LENGTH + 1)));
        assertThrows(ProtocolException.class, () -> Wire.split("a".repeat(Wire.MAX_LINE_LENGTH + 1)));
        assertThrows(ProtocolException.class, () -> Wire.split(" ".repeat(Wire.MAX_LINE_LENGTH)));
    }

    @Test
    @DisplayName("Names and messages from another computer arrive without angle brackets, so Swing cannot show them as a web page")
    void testNoMarkupFromTheNetwork() {
        GameSettings settings = new GameSettings();
        EventDecoder decoder = new EventDecoder(TestUserInterface.create(false), settings);
        List<Object> scoreboard = new ArrayList<>(List.of(Commands.REBUILD_SCOREBOARD, 2, 9, 9, true, true, true));
        for (int i = 0; i < TerrainType.basicTerrain().size(); i++) {
            scoreboard.add(true);
        }
        scoreboard.addAll(List.of("<html><img src=x>Ann", 1, 2, 3, "<<>>", 4, 5, 6));
        decoder.accept(Wire.join(scoreboard));
        assertEquals("htmlimg src=xAnn", settings.getPlayerName(0));
        assertEquals("?", settings.getPlayerName(1));
    }

    @Test
    @DisplayName("The final scores carry the bonus of goods, gold and ransom only when a player has one, and the bonus can be negative")
    void testFinalScoresWithBonus() {
        for (boolean withBonus : new boolean[] {false, true}) {
            List<Round> shown = new ArrayList<>();
            GameUserInterface target = (GameUserInterface) java.lang.reflect.Proxy.newProxyInstance(GameUserInterface.class.getClassLoader(),
                    new Class<?>[] {GameUserInterface.class}, (_, method, arguments) -> {
                        if (method.getName().equals("showGameOver")) {
                            shown.add((Round) arguments[0]);
                        }
                        return null;
                    });
            EventDecoder decoder = new EventDecoder(target, new GameSettings());
            List<Object> scoreboard = new ArrayList<>(List.of(Commands.REBUILD_SCOREBOARD, 2, 9, 9, true, true, true));
            for (int i = 0; i < TerrainType.basicTerrain().size(); i++) {
                scoreboard.add(true);
            }
            scoreboard.addAll(List.of("Ann", 1, 2, 3, "Bob", 4, 5, 6));
            decoder.accept(Wire.join(scoreboard));
            List<Object> over = new ArrayList<>(List.of(Commands.SHOW_GAME_OVER, 2, 1, 2, 3, 4, 5, 6, 7, 8));
            if (withBonus) {
                over.addAll(List.of(10, -3));
            }
            decoder.accept(Wire.join(over));
            Round round = shown.get(0);
            assertEquals(10 + (withBonus ? 10 : 0), round.getPlayer(0).getScore());
            assertEquals(26 + (withBonus ? -3 : 0), round.getPlayer(1).getScore());
            assertEquals(withBonus ? -3 : 0, round.getPlayer(1).getTerrainScore(TerrainType.OTHER));
        }
        EventDecoder decoder = new EventDecoder(TestUserInterface.create(false), new GameSettings());
        List<Object> scoreboard = new ArrayList<>(List.of(Commands.REBUILD_SCOREBOARD, 2, 9, 9, true, true, true));
        for (int i = 0; i < TerrainType.basicTerrain().size(); i++) {
            scoreboard.add(true);
        }
        scoreboard.addAll(List.of("Ann", 1, 2, 3, "Bob", 4, 5, 6));
        decoder.accept(Wire.join(scoreboard));
        assertThrows(ProtocolException.class, () -> decoder.accept(Wire.join(List.of(Commands.SHOW_GAME_OVER, 2, 1, 2, 3, 4, 5, 6, 7, 8, 10))),
                "One bonus is missing");
    }

    @Test
    @DisplayName("A batch applies its events one after the other, cannot hold a batch, and a bad event in it is a protocol error")
    void testBatch() {
        EventDecoder decoder = new EventDecoder(TestUserInterface.create(false), new GameSettings());
        String stack = Wire.join(List.of(Commands.UPDATE_STACK_SIZE, 5));
        assertDoesNotThrow(() -> decoder.accept(Wire.join(List.of(Commands.BATCH, stack, stack))));
        assertThrows(ProtocolException.class, () -> decoder.accept(Wire.join(List.of(Commands.BATCH, Wire.join(List.of(Commands.BATCH, stack))))));
        assertThrows(ProtocolException.class, () -> decoder.accept(Wire.join(List.of(Commands.BATCH, stack, "bogus"))));
        assertThrows(ProtocolException.class,
                () -> decoder.accept(Wire.join(List.of(Commands.BATCH, stack, Wire.join(List.of(Commands.PLACE_TILE, 1, 1))))));
    }

    @Test
    @DisplayName("Random lines never make the event decoder fail in another way")
    void testEventDecoderFuzz() {
        Random random = new Random(2);
        GameSettings settings = new GameSettings();
        EventDecoder decoder = new EventDecoder(TestUserInterface.create(false), settings);
        int accepted = 0;
        for (int i = 0; i < 20_000; i++) {
            try {
                decoder.accept(randomLine(random));
                accepted++;
            } catch (ProtocolException expected) {
                // the only allowed failure
            }
        }
        assertEquals(true, accepted > 0, "Some lines should be valid, or the test checks nothing");
    }

    @Test
    @DisplayName("Random lines never make the request decoder fail in another way")
    void testRequestDecoderFuzz() {
        Random random = new Random(3);
        List<String> accepted = new ArrayList<>();
        RequestDecoder decoder = new RequestDecoder(recordingSeat(accepted));
        for (int i = 0; i < 20_000; i++) {
            try {
                decoder.accept(randomLine(random));
            } catch (ProtocolException expected) {
                // the only allowed failure
            }
        }
        assertEquals(true, accepted.size() > 0);
        assertEquals(true, accepted.stream().allMatch(it -> COMMANDS.contains(it)));
    }

    @Test
    @DisplayName("Garbage with random bytes is rejected without any other failure")
    void testByteFuzz() {
        Random random = new Random(4);
        EventDecoder events = new EventDecoder(TestUserInterface.create(false), new GameSettings());
        RequestDecoder requests = new RequestDecoder(recordingSeat(new ArrayList<>()));
        for (int i = 0; i < 20_000; i++) {
            char[] characters = new char[1 + random.nextInt(60)];
            for (int j = 0; j < characters.length; j++) {
                characters[j] = (char) random.nextInt(256);
            }
            String line = new String(characters);
            assertThrowsOnlyProtocol(() -> events.accept(line));
            assertThrowsOnlyProtocol(() -> requests.accept(line));
        }
    }

    private static void assertThrowsOnlyProtocol(Runnable action) {
        try {
            action.run();
        } catch (ProtocolException expected) {
            // fine
        }
    }

    private static String randomLine(Random random) {
        List<String> tokens = new ArrayList<>();
        tokens.add(random.nextInt(10) == 0 ? "bogus" : COMMANDS.get(random.nextInt(COMMANDS.size())));
        IntStream.range(0, random.nextInt(12)).forEach(it -> tokens.add(WORDS.get(random.nextInt(WORDS.size()))));
        return String.join(" ", tokens);
    }

    private static ControllerFacade recordingSeat(List<String> accepted) {
        return (ControllerFacade) java.lang.reflect.Proxy.newProxyInstance(ControllerFacade.class.getClassLoader(),
                new Class<?>[] {ControllerFacade.class}, (_, method, _) -> {
                    accepted.add(switch (method.getName()) {
                        case "requestTilePlacement" -> Commands.PLACE_TILE;
                        case "requestTileSelection" -> Commands.SELECT_TILE;
                        case "requestTileRotation" -> Commands.ROTATE_TILE;
                        case "requestMeeplePlacement" -> Commands.PLACE_MEEPLE;
                        case "requestTowerAction" -> Commands.PLACE_TOWER;
                        case "requestBuyBack" -> Commands.BUY_BACK;
                        case "requestCaptureChoice" -> Commands.CHOOSE_CAPTURE;
                        case "requestSkip" -> Commands.SKIP;
                        default -> throw new IllegalStateException("The decoder called " + method.getName());
                    });
                    return null;
                });
    }
}
