package carcassonne.multiplayer.crypto;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.security.GeneralSecurityException;
import java.util.HexFormat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Tests the X25519 of the JDK against the vectors of RFC 7748 and our own checks.
 */
class X25519Test {
    private static final HexFormat HEX = HexFormat.of();
    private static final byte[] ALICE_PRIVATE = HEX.parseHex("77076d0a7318a57d3c16c17251b26645df4c2f87ebc0992ab177fba51db92c2a");
    private static final byte[] ALICE_PUBLIC = HEX.parseHex("8520f0098930a754748b7ddcb43ef75a0dbf3a0d26381af4eba4a98eaa9b4e6a");
    private static final byte[] BOB_PRIVATE = HEX.parseHex("5dab087e624a8a4b79e17f8b83800ee66f3bb1292618b6fd1c2f8b27ff88e0eb");
    private static final byte[] BOB_PUBLIC = HEX.parseHex("de9edb7d7b7dc1b4d35b61c2ece435373f8343c85b78674dadfc7e146f882b4f");
    private static final byte[] SHARED = HEX.parseHex("4a5d9d5ba4ce2de1728e3bf480350f25e07e21c947d19e3376f09b3c1e161742");

    @Test
    @DisplayName("The public keys and the shared secret are those of RFC 7748 section 6.1")
    void testRfcVectors() throws GeneralSecurityException {
        assertArrayEquals(ALICE_PUBLIC, X25519.publicKey(ALICE_PRIVATE));
        assertArrayEquals(BOB_PUBLIC, X25519.publicKey(BOB_PRIVATE));
        assertArrayEquals(SHARED, X25519.agree(ALICE_PRIVATE, BOB_PUBLIC));
        assertArrayEquals(SHARED, X25519.agree(BOB_PRIVATE, ALICE_PUBLIC));
    }

    @Test
    @DisplayName("The top bit of a public key is ignored, as RFC 7748 requires")
    void testTopBitIgnored() throws GeneralSecurityException {
        byte[] flipped = BOB_PUBLIC.clone();
        flipped[31] ^= (byte) 0x80;
        assertArrayEquals(SHARED, X25519.agree(ALICE_PRIVATE, flipped));
    }

    @Test
    @DisplayName("Keys of small order and keys of the wrong size are refused")
    void testBadKeys() {
        assertThrows(GeneralSecurityException.class, () -> X25519.agree(ALICE_PRIVATE, new byte[32]));
        byte[] one = new byte[32];
        one[0] = 1;
        assertThrows(GeneralSecurityException.class, () -> X25519.agree(ALICE_PRIVATE, one));
        assertThrows(GeneralSecurityException.class, () -> X25519.agree(ALICE_PRIVATE, new byte[31]));
        assertThrows(GeneralSecurityException.class, () -> X25519.agree(new byte[33], BOB_PUBLIC));
    }
}
