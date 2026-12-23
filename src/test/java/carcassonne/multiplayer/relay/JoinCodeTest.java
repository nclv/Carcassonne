package carcassonne.multiplayer.relay;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import carcassonne.multiplayer.RoomId;

/**
 * Tests the join code that a host gives to a remote player.
 */
class JoinCodeTest {
    private static final String ROOM = RoomId.create("test-access-key");
    private static final byte[] KEY = new byte[32];
    private static final String RELAY = "carcassonne-relay.example.workers.dev";

    static {
        Arrays.fill(KEY, (byte) 7);
    }

    @Test
    @DisplayName("A join code survives the trip through text")
    void testRoundTrip() {
        JoinCode code = new JoinCode(RELAY, ROOM, 2, KEY);
        JoinCode parsed = JoinCode.parse(code.format());
        assertEquals(RELAY, parsed.host());
        assertEquals(ROOM, parsed.roomId());
        assertEquals(2, parsed.seat());
        assertArrayEquals(KEY, parsed.key());
        assertEquals("wss://" + RELAY + "/ws/" + ROOM, parsed.uri().toString());
    }

    @Test
    @DisplayName("Spaces around the code and capitals in the relay name are tolerated")
    void testTolerance() {
        JoinCode parsed = JoinCode.parse("  " + new JoinCode(RELAY, ROOM, 0, KEY).format().replace(RELAY, RELAY.toUpperCase()) + "\n");
        assertEquals(RELAY, parsed.host());
    }

    @Test
    @DisplayName("Only a relay on the local machine may use an unencrypted address and a port")
    void testLocalRelay() {
        JoinCode local = new JoinCode("localhost:8787", ROOM, 1, KEY);
        assertEquals("ws://localhost:8787/ws/" + ROOM, local.uri().toString());
        assertEquals("localhost:8787", JoinCode.parse(local.format()).host());
        assertThrows(IllegalArgumentException.class, () -> new JoinCode("example.com:443", ROOM, 1, KEY));
        assertThrows(IllegalArgumentException.class, () -> new JoinCode("localhost:99999", ROOM, 1, KEY));
    }

    @Test
    @DisplayName("Texts that are not join codes are refused without showing the key")
    void testInvalid() {
        String good = new JoinCode(RELAY, ROOM, 2, KEY).format();
        String keyText = new JoinCode(RELAY, ROOM, 2, KEY).keyText();
        String nonCanonical = good.substring(0, good.length() - 1) + "d";
        List<String> bad = Arrays.asList(null, "", " ", "hello", "carcassonne1/", "carcassonne2/" + good.substring(13), good + "/x",
                good.replace("/2/", "/5/"), good.replace("/2/", "/a/"), good.replace("/2/", "/-1/"), good.replace("/2/", "/10/"),
                good.replace(RELAY, "relay"), good.replace(RELAY, "127.0.0.1"), good.replace(RELAY, "1.2.3.4"), good.replace(RELAY, "exa mple.com"),
                good.replace(RELAY, "-bad.example.com"), good.replace(RELAY, "example.com:443"), good.replace(ROOM, ROOM.substring(1)),
                good.substring(0, good.length() - 1), good + "A", nonCanonical, good.replace(keyText, keyText.replace('B', '+')), "x".repeat(1000));
        for (String text : bad) {
            IllegalArgumentException exception = assertThrows(IllegalArgumentException.class, () -> JoinCode.parse(text), String.valueOf(text));
            assertFalse(exception.getMessage().contains(keyText));
        }
    }

    @Test
    @DisplayName("The parts are checked when a code is made, and the key is copied")
    void testConstruction() {
        assertThrows(IllegalArgumentException.class, () -> new JoinCode(RELAY, "short", 1, KEY));
        assertThrows(IllegalArgumentException.class, () -> new JoinCode(RELAY, ROOM, 5, KEY));
        assertThrows(IllegalArgumentException.class, () -> new JoinCode(RELAY, ROOM, -1, KEY));
        assertThrows(IllegalArgumentException.class, () -> new JoinCode(RELAY, ROOM, 1, new byte[31]));
        byte[] key = KEY.clone();
        JoinCode code = new JoinCode(RELAY, ROOM, 1, key);
        key[0] = 0;
        code.key()[1] = 0;
        assertArrayEquals(KEY, code.key());
    }

    @Test
    @DisplayName("Printing a join code never shows the key")
    void testToString() {
        JoinCode code = new JoinCode(RELAY, ROOM, 1, KEY);
        assertFalse(code.toString().contains(code.keyText()));
        assertFalse(code.toString().contains(ROOM));
    }
}
