package carcassonne.multiplayer.crypto;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;

import javax.crypto.Cipher;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Runs the test vectors of Project Wycheproof (Apache License 2.0), which contain edge cases and attacks that known
 * test vectors do not, against the two primitives the handshake uses: X25519 and ChaCha20-Poly1305 of the JDK.
 */
class WycheproofTest {
    private static final HexFormat HEX = HexFormat.of();

    private static List<String[]> load(String name) throws IOException {
        List<String[]> rows = new ArrayList<>();
        try (InputStream stream = WycheproofTest.class.getResourceAsStream(name);
                BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            for (String line = reader.readLine(); line != null; line = reader.readLine()) {
                if (!line.isEmpty() && line.charAt(0) != '#') {
                    rows.add(line.split("\t", -1));
                }
            }
        }
        return rows;
    }

    @Test
    @DisplayName("X25519: every valid vector gives the expected secret and no vector gives a wrong one")
    void testX25519() throws IOException {
        List<String[]> rows = load("wycheproof-x25519.tsv");
        assertEquals(518, rows.size());
        int rejected = 0;
        for (String[] row : rows) {
            String id = "test " + row[0] + " (" + row[2] + ")";
            byte[] expected = HEX.parseHex(row[5]);
            byte[] computed = null;
            try {
                computed = X25519.agree(HEX.parseHex(row[3]), HEX.parseHex(row[4]));
            } catch (GeneralSecurityException exception) {
                rejected++;
                boolean zeroSecret = Arrays.equals(expected, new byte[expected.length]);
                assertTrue(!"valid".equals(row[1]) && zeroSecret, id + " was refused but its secret is not all zeros");
            }
            if (computed != null) {
                assertArrayEquals(expected, computed, id);
            }
        }
        // the 31 vectors whose secret is all zeros are the ones we refuse on purpose, and nothing else may be refused
        assertEquals(31, rejected);
    }

    @Test
    @DisplayName("ChaCha20-Poly1305: valid vectors encrypt and decrypt as expected, invalid ones never decrypt")
    void testChaCha20Poly1305() throws IOException, GeneralSecurityException {
        List<String[]> rows = load("wycheproof-chacha20-poly1305.tsv");
        assertEquals(325, rows.size());
        for (String[] row : rows) {
            String id = "test " + row[0] + " (" + row[2] + ")";
            byte[] key = HEX.parseHex(row[3]);
            byte[] nonce = HEX.parseHex(row[4]);
            byte[] aad = HEX.parseHex(row[5]);
            byte[] message = HEX.parseHex(row[6]);
            byte[] sealed = HEX.parseHex(row[7] + row[8]);
            if (nonce.length != 12) {
                assertThrows(GeneralSecurityException.class, () -> NoiseCipher.aead(Cipher.DECRYPT_MODE, key, nonce, aad, sealed), id);
                continue;
            }
            if ("valid".equals(row[1])) {
                assertArrayEquals(sealed, NoiseCipher.aead(Cipher.ENCRYPT_MODE, key, nonce, aad, message), id);
                assertArrayEquals(message, NoiseCipher.aead(Cipher.DECRYPT_MODE, key, nonce, aad, sealed), id);
            } else if ("invalid".equals(row[1])) {
                assertThrows(GeneralSecurityException.class, () -> NoiseCipher.aead(Cipher.DECRYPT_MODE, key, nonce, aad, sealed), id);
            } else {
                fail(id + " has the result " + row[1]);
            }
        }
    }
}
