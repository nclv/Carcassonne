package carcassonne.multiplayer.relay;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.security.SecureRandom;
import java.util.HashSet;
import java.util.Optional;
import java.util.Random;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import carcassonne.multiplayer.Admission;
import carcassonne.multiplayer.ProtocolException;

/**
 * Tests the word list, the invitation codes, the words that host and player compare, and the lines of the admission.
 */
class InviteCodeTest {
    @Test
    @DisplayName("The word list has 1024 different short lowercase words")
    void testWordList() {
        Set<String> words = new HashSet<>();
        for (int i = 0; i < WordList.SIZE; i++) {
            String word = WordList.word(i);
            assertTrue(word.matches("[a-z]{3,9}"), word);
            assertTrue(words.add(word), "twice: " + word);
            assertEquals(i, WordList.indexOf(word));
        }
        assertEquals(-1, WordList.indexOf("zzzzzz"));
    }

    @Test
    @DisplayName("A random code has three words, and what a person types is read back to the same code")
    void testRandomAndParse() {
        SecureRandom random = new SecureRandom();
        for (int i = 0; i < 200; i++) {
            String code = InviteCode.random(random);
            assertTrue(code.matches("[a-z]{3,9}-[a-z]{3,9}-[a-z]{3,9}"), code);
            assertEquals(Optional.of(code), InviteCode.parse(code));
            assertEquals(Optional.of(code), InviteCode.parse("  " + code.toUpperCase().replace('-', ' ') + " "));
            assertEquals(Optional.of(code), InviteCode.parse(code.replace("-", ", ")));
        }
    }

    @Test
    @DisplayName("Anything that is not three words of the list is not a code")
    void testParseRefuses() {
        String first = WordList.word(0);
        String second = WordList.word(1);
        String third = WordList.word(2);
        for (String bad : new String[] {null, "", " ", first, first + "-" + second, first + "-" + second + "-" + third + "-" + first,
                first + "-" + second + "-zzzzzz", first + "-" + second + "-" + "x".repeat(200), "carcassonne1/relay.example.com/x/1/y",
                first + second + third}) {
            assertEquals(Optional.empty(), InviteCode.parse(bad), String.valueOf(bad));
        }
    }

    @Test
    @DisplayName("The codes do not repeat in a thousand tries, so players do not meet by accident")
    void testCodesSpread() {
        SecureRandom random = new SecureRandom();
        Set<String> codes = new HashSet<>();
        for (int i = 0; i < 1_000; i++) {
            codes.add(InviteCode.random(random));
        }
        assertTrue(codes.size() > 995, "only " + codes.size() + " different codes");
    }

    @Test
    @DisplayName("The words of a handshake depend on its hash, are three words of the list, and are stable")
    void testVerificationWords() {
        Random random = new Random(5);
        byte[] hash = new byte[32];
        random.nextBytes(hash);
        String words = Verification.words(hash);
        assertEquals(words, Verification.words(hash.clone()));
        String[] parts = words.split(" ");
        assertEquals(3, parts.length);
        for (String part : parts) {
            assertTrue(WordList.indexOf(part) >= 0, part);
        }
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < 500; i++) {
            random.nextBytes(hash);
            seen.add(Verification.words(hash));
        }
        assertTrue(seen.size() > 495, "different handshakes should almost always give different words");
        byte[] changed = hash.clone();
        changed[31] ^= 1;
        assertNotEquals(Verification.words(hash), Verification.words(changed));
    }

    @Test
    @DisplayName("The request to join and the answer of the host survive the round trip, and names are cleaned")
    void testAdmission() {
        Admission.Request request = Admission.parseRequest(Admission.request("amber-fox-river", "  Zo\u00eb \u202e  Smith\u0007 "));
        assertEquals("amber-fox-river", request.code());
        assertEquals("Zo\u00eb Smith", request.name());
        assertEquals("", Admission.parseRequest(Admission.request("amber-fox-river", "")).name());
        String markup = Admission.parseRequest(Admission.request("amber-fox-river", "<html><img src='http://x.example/a.png'>Bob")).name();
        assertFalse(markup.contains("<") || markup.contains(">"), "Swing would show this as a web page: " + markup);
        assertEquals(Admission.MAX_NAME_LENGTH, Admission.parseRequest(Admission.request("amber-fox-river", "x".repeat(500))).name().length());
        assertEquals(Optional.of("token_-123"), Admission.parseAnswer(Admission.approved("token_-123")));
        assertEquals(Optional.empty(), Admission.parseAnswer(Admission.denied()));
    }

    @Test
    @DisplayName("Anything else is not a request or an answer")
    void testAdmissionRefuses() {
        for (String bad : new String[] {"hello 1 x", "visit", "visit 2 amber-fox-river ~", "visit 1 ~ ~", "visit 1 a b c", "approved", "approved a b",
                "denied x", "chat hi"}) {
            assertThrows(ProtocolException.class, () -> Admission.parseRequest(bad), bad);
            if (!bad.startsWith("denied") && !bad.startsWith("approved")) {
                assertThrows(ProtocolException.class, () -> Admission.parseAnswer(bad), bad);
            }
        }
        assertFalse(Admission.request("amber-fox-river", "a b").contains(" a b"), "a space in a name is escaped");
    }
}
