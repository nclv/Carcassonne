package carcassonne.multiplayer.crypto;

import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Arrays;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * The SymmetricState of the Noise specification (section 5.2) with SHA-256 and the HKDF of section 4.3.
 */
final class NoiseSymmetric {
    static final int HASH_BYTES = 32;
    private static final String HMAC = "HmacSHA256";

    private byte[] chainingKey;
    private byte[] hash;
    private final NoiseCipher cipher = new NoiseCipher();

    /**
     * Starts from the protocol name.
     * @param protocolName is the name, for example Noise_NNpsk0_25519_ChaChaPoly_SHA256.
     * @throws NoiseException if the platform has no SHA-256.
     */
    NoiseSymmetric(byte[] protocolName) throws NoiseException {
        if (protocolName.length <= HASH_BYTES) {
            hash = Arrays.copyOf(protocolName, HASH_BYTES);
        } else {
            hash = sha256(protocolName);
        }
        chainingKey = hash.clone();
    }

    void mixKey(byte[] inputKeyMaterial) throws NoiseException {
        byte[][] output = hkdf(chainingKey, inputKeyMaterial, 2);
        chainingKey = output[0];
        cipher.initializeKey(output[1]);
        Arrays.fill(output[1], (byte) 0);
    }

    void mixHash(byte[] data) throws NoiseException {
        byte[] joined = Arrays.copyOf(hash, hash.length + data.length);
        System.arraycopy(data, 0, joined, hash.length, data.length);
        hash = sha256(joined);
    }

    void mixKeyAndHash(byte[] inputKeyMaterial) throws NoiseException {
        byte[][] output = hkdf(chainingKey, inputKeyMaterial, 3);
        chainingKey = output[0];
        mixHash(output[1]);
        cipher.initializeKey(output[2]);
        Arrays.fill(output[1], (byte) 0);
        Arrays.fill(output[2], (byte) 0);
    }

    byte[] encryptAndHash(byte[] plaintext) throws NoiseException {
        byte[] ciphertext = cipher.encryptWithAd(hash, plaintext);
        mixHash(ciphertext);
        return ciphertext;
    }

    byte[] decryptAndHash(byte[] ciphertext) throws NoiseException {
        byte[] plaintext = cipher.decryptWithAd(hash, ciphertext);
        mixHash(ciphertext);
        return plaintext;
    }

    byte[] handshakeHash() {
        return hash.clone();
    }

    /**
     * Ends the handshake: two keys for the two directions. The first is for the initiator to send.
     * @return the ciphers, first the one of the initiator sending.
     * @throws NoiseException if the platform has no HMAC-SHA256.
     */
    NoiseCipher[] split() throws NoiseException {
        byte[][] output = hkdf(chainingKey, new byte[0], 2);
        NoiseCipher[] ciphers = {new NoiseCipher(output[0]), new NoiseCipher(output[1])};
        Arrays.fill(output[0], (byte) 0);
        Arrays.fill(output[1], (byte) 0);
        return ciphers;
    }

    void erase() {
        Arrays.fill(chainingKey, (byte) 0);
        cipher.erase();
    }

    private static byte[][] hkdf(byte[] chainingKey, byte[] inputKeyMaterial, int outputs) throws NoiseException {
        byte[] temporaryKey = hmac(chainingKey, inputKeyMaterial);
        byte[][] result = new byte[outputs][];
        byte[] previous = new byte[0];
        for (int i = 0; i < outputs; i++) {
            byte[] message = Arrays.copyOf(previous, previous.length + 1);
            message[previous.length] = (byte) (i + 1);
            result[i] = hmac(temporaryKey, message);
            previous = result[i];
        }
        Arrays.fill(temporaryKey, (byte) 0);
        return result;
    }

    private static byte[] hmac(byte[] key, byte[] data) throws NoiseException {
        try {
            Mac mac = Mac.getInstance(HMAC);
            mac.init(new SecretKeySpec(key, HMAC));
            return mac.doFinal(data);
        } catch (GeneralSecurityException exception) {
            throw new NoiseException("HMAC-SHA256 is not available.", exception);
        }
    }

    private static byte[] sha256(byte[] data) throws NoiseException {
        try {
            return MessageDigest.getInstance("SHA-256").digest(data);
        } catch (GeneralSecurityException exception) {
            throw new NoiseException("SHA-256 is not available.", exception);
        }
    }
}
