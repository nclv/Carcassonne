package carcassonne.multiplayer.crypto;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.security.GeneralSecurityException;
import java.util.Arrays;

import javax.crypto.AEADBadTagException;
import javax.crypto.Cipher;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * The CipherState of the Noise specification (section 5.1): a key and a counter that is the nonce of ChaCha20-Poly1305.
 * Not thread safe on its own, the owners synchronize.
 */
final class NoiseCipher {
    static final int TAG_BYTES = 16;
    private static final int KEY_BYTES = 32;
    private static final int NONCE_BYTES = 12;

    private byte[] key;
    private long nonce;

    /**
     * Creates a state without a key, which passes everything through (as the specification says before the first key).
     */
    NoiseCipher() {
        key = null;
    }

    /**
     * Creates a state with a key.
     * @param key is the 32 byte key, which is copied.
     */
    NoiseCipher(byte[] key) {
        initializeKey(key);
    }

    boolean hasKey() {
        return key != null;
    }

    void initializeKey(byte[] newKey) {
        if (newKey.length != KEY_BYTES) {
            throw new IllegalArgumentException("A key has " + KEY_BYTES + " bytes.");
        }
        erase();
        key = newKey.clone();
        nonce = 0;
    }

    byte[] encryptWithAd(byte[] associatedData, byte[] plaintext) throws NoiseException {
        if (key == null) {
            return plaintext.clone();
        }
        checkNonce();
        try {
            byte[] ciphertext = aead(Cipher.ENCRYPT_MODE, key, nonceBytes(), associatedData, plaintext);
            nonce++;
            return ciphertext;
        } catch (GeneralSecurityException exception) {
            throw new NoiseException("Encryption failed.", exception);
        }
    }

    byte[] decryptWithAd(byte[] associatedData, byte[] ciphertext) throws NoiseException {
        if (key == null) {
            return ciphertext.clone();
        }
        if (ciphertext.length < TAG_BYTES) {
            throw new NoiseException("The message is too short.");
        }
        checkNonce();
        try {
            byte[] plaintext = aead(Cipher.DECRYPT_MODE, key, nonceBytes(), associatedData, ciphertext);
            nonce++; // the counter moves only for a message that was accepted
            return plaintext;
        } catch (AEADBadTagException exception) {
            throw new NoiseException("The message did not authenticate.");
        } catch (GeneralSecurityException exception) {
            throw new NoiseException("Decryption failed.", exception);
        }
    }

    /** Overwrites the key. */
    void erase() {
        if (key != null) {
            Arrays.fill(key, (byte) 0);
            key = null;
        }
    }

    private void checkNonce() throws NoiseException {
        if (nonce == -1L) { // 2^64 - 1 is reserved by the specification
            throw new NoiseException("The key has encrypted too many messages.");
        }
    }

    private byte[] nonceBytes() {
        return ByteBuffer.allocate(NONCE_BYTES).order(ByteOrder.LITTLE_ENDIAN).position(4).putLong(nonce).array();
    }

    /**
     * ChaCha20-Poly1305 of RFC 8439 with the JDK. The tag is the last 16 bytes of the ciphertext.
     * @param mode is {@link Cipher#ENCRYPT_MODE} or {@link Cipher#DECRYPT_MODE}.
     * @param key is the 32 byte key.
     * @param nonce is the 12 byte nonce, which must never repeat under one key.
     * @param associatedData is authenticated but not encrypted.
     * @param input is the plaintext, or the ciphertext with its tag.
     * @return the ciphertext with its tag, or the plaintext.
     * @throws GeneralSecurityException if the key or nonce is invalid, or the tag is wrong ({@link AEADBadTagException}).
     */
    static byte[] aead(int mode, byte[] key, byte[] nonce, byte[] associatedData, byte[] input) throws GeneralSecurityException {
        Cipher cipher = Cipher.getInstance("ChaCha20-Poly1305");
        cipher.init(mode, new SecretKeySpec(key, "ChaCha20"), new IvParameterSpec(nonce));
        if (associatedData.length > 0) {
            cipher.updateAAD(associatedData);
        }
        return cipher.doFinal(input);
    }
}
