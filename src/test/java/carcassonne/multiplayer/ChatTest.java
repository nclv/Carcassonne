package carcassonne.multiplayer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Tests the cleaning of chat messages.
 */
class ChatTest {
    @Test
    @DisplayName("Ordinary text is kept and runs of spaces become one space")
    void testOrdinary() {
        assertEquals(Optional.of("Good luck, have fun"), Chat.clean("  Good luck,\t have   fun \n"));
        assertEquals(Optional.of("Voil\u00e0 \u00e9t\u00e9 \u4f60\u597d"), Chat.clean("Voil\u00e0 \u00e9t\u00e9 \u4f60\u597d"));
    }

    @Test
    @DisplayName("Control characters, text direction marks, invisible characters and private characters are removed")
    void testUnsafeCharacters() {
        assertEquals(Optional.of("abc"), Chat.clean("a\u0000b\u001bc"));
        assertEquals(Optional.of("abc"), Chat.clean("a\u202eb\u2066c\u2069"));
        assertEquals(Optional.of("ab"), Chat.clean("a\u200bb\ufeff"));
        assertEquals(Optional.of("ab"), Chat.clean("a\ue000b"));
        assertEquals(Optional.of("a b"), Chat.clean("a\u00a0\u2003b"));
    }

    @Test
    @DisplayName("Nothing is left of a message that has no visible character")
    void testEmpty() {
        assertEquals(Optional.empty(), Chat.clean(null));
        assertEquals(Optional.empty(), Chat.clean(""));
        assertEquals(Optional.empty(), Chat.clean(" \t\n \u200b\u202e"));
    }

    @Test
    @DisplayName("A long message is cut at the limit and never in the middle of a character")
    void testLength() {
        assertEquals(Chat.MAX_LENGTH, Chat.clean("x".repeat(5_000)).orElseThrow().length());
        String emojis = "\ud83c\udff0".repeat(5_000); // castle, two UTF-16 units each
        String cut = Chat.clean(emojis).orElseThrow();
        assertEquals(Chat.MAX_LENGTH, cut.codePointCount(0, cut.length()));
        assertTrue(cut.codePoints().allMatch(codePoint -> codePoint == 0x1F3F0));
    }

    @Test
    @DisplayName("Only the seats, the host and the game can be a sender")
    void testSenders() {
        assertTrue(Chat.isSender(Chat.HOST, 3));
        assertTrue(Chat.isSender(Chat.GAME, 3));
        assertTrue(Chat.isSender(0, 3));
        assertTrue(Chat.isSender(2, 3));
        assertFalse(Chat.isSender(3, 3));
        assertFalse(Chat.isSender(-3, 3));
    }
}
