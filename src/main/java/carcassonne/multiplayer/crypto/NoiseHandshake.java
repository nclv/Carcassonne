package carcassonne.multiplayer.crypto;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.Arrays;

/**
 * The Noise handshake {@code Noise_NNpsk0_25519_ChaChaPoly_SHA256} (revision 34 of the specification,
 * noiseprotocol.org), written as the specification describes it and nothing else:
 *
 * <pre>
 * NNpsk0:
 *   -&gt; psk, e
 *   &lt;- e, ee
 * </pre>
 *
 * Both sides know a 256 bit secret chosen at random (the pre-shared key) and nobody else does. Each side adds a fresh
 * X25519 key, so a later leak of the secret does not open earlier sessions. The key and the prologue (the context both
 * sides must agree on, for example the room and the seat) go into every key, so a wrong key, room or seat makes the
 * first message fail to authenticate.
 * <p>
 * The initiator calls {@link #writeMessage}, then {@link #readMessage}; the responder calls them in the other order.
 * Any failure ends the handshake for good: the caller must close the connection. A second try on the same object is
 * refused.
 */
public final class NoiseHandshake {
    /** The name of the protocol, which both sides hash into the start state. */
    public static final String PROTOCOL_NAME = "Noise_NNpsk0_25519_ChaChaPoly_SHA256";
    /** The size of the pre-shared key in bytes. */
    public static final int PSK_BYTES = 32;
    /** The largest message the specification allows. */
    public static final int MAX_MESSAGE = 65_535;

    private final boolean initiator;
    private final byte[] psk;
    private final NoiseSymmetric symmetric;
    private final byte[] ephemeralPrivate;
    private byte[] remotePublic;
    private int step;
    private boolean failed;
    private NoiseTransport transport;

    private NoiseHandshake(boolean initiator, byte[] psk, byte[] prologue, byte[] ephemeralPrivate) throws NoiseException {
        if (psk.length != PSK_BYTES) {
            throw new IllegalArgumentException("The pre-shared key has " + PSK_BYTES + " bytes.");
        }
        this.initiator = initiator;
        this.psk = psk.clone();
        this.ephemeralPrivate = ephemeralPrivate;
        symmetric = new NoiseSymmetric(PROTOCOL_NAME.getBytes(StandardCharsets.US_ASCII));
        symmetric.mixHash(prologue);
    }

    /**
     * Starts the side that sends first.
     * @param psk is the pre-shared key, 32 random bytes. It is copied.
     * @param prologue is the context both sides must give the same.
     * @return the handshake.
     * @throws NoiseException if the platform has no SHA-256.
     */
    public static NoiseHandshake initiator(byte[] psk, byte[] prologue) throws NoiseException {
        return new NoiseHandshake(true, psk, prologue, X25519.generatePrivateKey());
    }

    /**
     * Starts the side that answers.
     * @param psk is the pre-shared key, 32 random bytes. It is copied.
     * @param prologue is the context both sides must give the same.
     * @return the handshake.
     * @throws NoiseException if the platform has no SHA-256.
     */
    public static NoiseHandshake responder(byte[] psk, byte[] prologue) throws NoiseException {
        return new NoiseHandshake(false, psk, prologue, X25519.generatePrivateKey());
    }

    /** Only for the test vectors of the specification, which fix the ephemeral key. */
    static NoiseHandshake withEphemeral(boolean initiator, byte[] psk, byte[] prologue, byte[] ephemeralPrivate) throws NoiseException {
        return new NoiseHandshake(initiator, psk, prologue, ephemeralPrivate.clone());
    }

    /**
     * Makes the next message of this side.
     * @param payload is sent encrypted with the message, it may be empty.
     * @return the message to send.
     * @throws NoiseException if it fails.
     */
    public synchronized byte[] writeMessage(byte[] payload) throws NoiseException {
        int expected = initiator ? 0 : 1;
        check(step == expected, "It is not the turn of this side to write.");
        if (payload.length > MAX_MESSAGE - X25519.SIZE - NoiseCipher.TAG_BYTES) {
            throw new NoiseException("The payload is too long.");
        }
        try {
            if (initiator) {
                symmetric.mixKeyAndHash(psk); // the psk token
            }
            byte[] publicKey = X25519.publicKey(ephemeralPrivate);
            symmetric.mixHash(publicKey); // the e token ...
            symmetric.mixKey(publicKey); // ... which also mixes the key in a handshake with a psk
            if (!initiator) {
                symmetric.mixKey(X25519.agree(ephemeralPrivate, remotePublic)); // the ee token
            }
            byte[] encrypted = symmetric.encryptAndHash(payload);
            byte[] message = Arrays.copyOf(publicKey, publicKey.length + encrypted.length);
            System.arraycopy(encrypted, 0, message, publicKey.length, encrypted.length);
            step++;
            if (!initiator) {
                complete();
            }
            return message;
        } catch (GeneralSecurityException exception) {
            throw fail("The key exchange failed.", exception);
        } catch (NoiseException exception) {
            failed = true;
            throw exception;
        }
    }

    /**
     * Reads the next message of the other side.
     * @param message is the message as it came.
     * @return the payload that came with it.
     * @throws NoiseException if the message is not valid for this key, prologue and state.
     */
    public synchronized byte[] readMessage(byte[] message) throws NoiseException {
        int expected = initiator ? 1 : 0;
        check(step == expected, "It is not the turn of this side to read.");
        if (message.length < X25519.SIZE + NoiseCipher.TAG_BYTES || message.length > MAX_MESSAGE) {
            failed = true;
            throw new NoiseException("The message has an invalid size.");
        }
        try {
            if (!initiator) {
                symmetric.mixKeyAndHash(psk); // the psk token
            }
            byte[] remote = Arrays.copyOfRange(message, 0, X25519.SIZE);
            symmetric.mixHash(remote); // the e token ...
            symmetric.mixKey(remote); // ... which also mixes the key in a handshake with a psk
            if (initiator) {
                symmetric.mixKey(X25519.agree(ephemeralPrivate, remote)); // the ee token
            }
            byte[] payload = symmetric.decryptAndHash(Arrays.copyOfRange(message, X25519.SIZE, message.length));
            remotePublic = remote;
            step++;
            if (initiator) {
                complete();
            }
            return payload;
        } catch (GeneralSecurityException exception) {
            throw fail("The key exchange failed.", exception);
        } catch (NoiseException exception) {
            failed = true;
            throw exception;
        }
    }

    /**
     * Tells whether both messages were exchanged.
     * @return true when {@link #transport()} may be called.
     */
    public synchronized boolean isComplete() {
        return transport != null;
    }

    /**
     * Gives the session after a complete handshake. The handshake cannot be used any more afterwards.
     * @return the session.
     */
    public synchronized NoiseTransport transport() {
        if (transport == null) {
            throw new IllegalStateException("The handshake is not complete.");
        }
        return transport;
    }

    private void complete() throws NoiseException {
        NoiseCipher[] ciphers = symmetric.split();
        byte[] hash = symmetric.handshakeHash();
        transport = initiator ? new NoiseTransport(ciphers[0], ciphers[1], hash) : new NoiseTransport(ciphers[1], ciphers[0], hash);
        symmetric.erase();
        Arrays.fill(ephemeralPrivate, (byte) 0);
        Arrays.fill(psk, (byte) 0);
    }

    private void check(boolean condition, String message) {
        if (failed || transport != null || !condition) {
            throw new IllegalStateException(failed ? "The handshake has failed." : message);
        }
    }

    private NoiseException fail(String message, Throwable cause) {
        failed = true;
        return new NoiseException(message, cause);
    }
}
