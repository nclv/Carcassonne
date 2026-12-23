package carcassonne.multiplayer.crypto;

import java.math.BigInteger;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.SecureRandom;
import java.security.spec.NamedParameterSpec;
import java.security.spec.XECPrivateKeySpec;
import java.security.spec.XECPublicKeySpec;

import javax.crypto.KeyAgreement;

/**
 * X25519 (RFC 7748) with the key agreement of the JDK. Keys are the 32 byte little-endian strings of the RFC.
 */
final class X25519 {
    /** The size of keys and shared secrets in bytes. */
    static final int SIZE = 32;
    private static final BigInteger BASE_POINT = BigInteger.valueOf(9);
    private static final SecureRandom RANDOM = new SecureRandom();

    private X25519() {
        // static use only
    }

    /**
     * Makes a new private key.
     * @return 32 random bytes.
     */
    static byte[] generatePrivateKey() {
        byte[] privateKey = new byte[SIZE];
        RANDOM.nextBytes(privateKey);
        return privateKey;
    }

    /**
     * Computes the public key of a private key.
     * @param privateKey is the private key.
     * @return the public key.
     * @throws GeneralSecurityException if the platform refuses.
     */
    static byte[] publicKey(byte[] privateKey) throws GeneralSecurityException {
        return agree(privateKey, toLittleEndian(BASE_POINT));
    }

    /**
     * Computes the shared secret. A result that is all zeros, which a public key of small order causes, is refused.
     * @param privateKey is our private key.
     * @param peerPublicKey is the public key of the other side.
     * @return the shared secret.
     * @throws GeneralSecurityException if the key is refused or the secret is all zeros.
     */
    static byte[] agree(byte[] privateKey, byte[] peerPublicKey) throws GeneralSecurityException {
        if (privateKey.length != SIZE || peerPublicKey.length != SIZE) {
            throw new GeneralSecurityException("Keys have 32 bytes.");
        }
        byte[] u = peerPublicKey.clone();
        u[SIZE - 1] &= 0x7f; // RFC 7748: the top bit of a public key is ignored
        KeyFactory factory = KeyFactory.getInstance("X25519");
        KeyAgreement agreement = KeyAgreement.getInstance("X25519");
        agreement.init(factory.generatePrivate(new XECPrivateKeySpec(NamedParameterSpec.X25519, privateKey.clone())));
        agreement.doPhase(factory.generatePublic(new XECPublicKeySpec(NamedParameterSpec.X25519, fromLittleEndian(u))), true);
        byte[] secret = agreement.generateSecret();
        int any = 0;
        for (byte value : secret) {
            any |= value;
        }
        if (any == 0) {
            throw new GeneralSecurityException("The public key has a small order.");
        }
        return secret;
    }

    private static BigInteger fromLittleEndian(byte[] bytes) {
        byte[] reversed = new byte[bytes.length];
        for (int i = 0; i < bytes.length; i++) {
            reversed[i] = bytes[bytes.length - 1 - i];
        }
        return new BigInteger(1, reversed);
    }

    private static byte[] toLittleEndian(BigInteger value) {
        byte[] result = new byte[SIZE];
        byte[] bigEndian = value.toByteArray();
        for (int i = 0; i < bigEndian.length && i < SIZE; i++) {
            result[i] = bigEndian[bigEndian.length - 1 - i];
        }
        return result;
    }
}
