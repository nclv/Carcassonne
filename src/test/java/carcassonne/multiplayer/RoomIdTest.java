package carcassonne.multiplayer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Tests that the room ids match what the relay computes.
 */
class RoomIdTest {
    private static final String KEY = "secret-access-key";

    @Test
    @DisplayName("The id of a known nonce is the same as the one the relay test checks")
    void testSharedVector() {
        byte[] nonce = new byte[16];
        for (int i = 0; i < nonce.length; i++) {
            nonce[i] = (byte) i;
        }
        assertEquals("AAECAwQFBgcICQoLDA0OD5_yGMhUbn69aHIT5fIu8ZaYSxKU0hR2adkgQu82Fq-l", RoomId.create(KEY, nonce));
    }

    @Test
    @DisplayName("New ids have the right shape and are different every time")
    void testShapeAndUniqueness() {
        Set<String> ids = new HashSet<>();
        for (int i = 0; i < 100; i++) {
            String id = RoomId.create(KEY);
            assertEquals(RoomId.LENGTH, id.length());
            assertTrue(RoomId.hasShape(id));
            ids.add(id);
        }
        assertEquals(100, ids.size());
    }

    @Test
    @DisplayName("The key changes the tag but not the nonce")
    void testKeyMatters() {
        byte[] nonce = new byte[16];
        String first = RoomId.create(KEY, nonce);
        String second = RoomId.create(KEY + "x", nonce);
        assertNotEquals(first, second);
        assertEquals(first.substring(0, 21), second.substring(0, 21));
    }

    @Test
    @DisplayName("Texts of the wrong shape are recognised")
    void testHasShape() {
        String id = RoomId.create(KEY);
        assertFalse(RoomId.hasShape(null));
        assertFalse(RoomId.hasShape(""));
        assertFalse(RoomId.hasShape(id + "A"));
        assertFalse(RoomId.hasShape(id.substring(1)));
        assertFalse(RoomId.hasShape(id.substring(1) + "="));
        assertFalse(RoomId.hasShape(id.substring(1) + "+"));
        assertFalse(RoomId.hasShape(id.substring(1) + "\n"));
    }

    @Test
    @DisplayName("A nonce of the wrong size is refused")
    void testNonceSize() {
        assertThrows(IllegalArgumentException.class, () -> RoomId.create(KEY, new byte[15]));
    }
}
