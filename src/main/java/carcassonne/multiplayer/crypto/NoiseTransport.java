package carcassonne.multiplayer.crypto;

/**
 * The two directions of an established Noise session. Every message has a counter as its nonce, so a message that is
 * repeated, dropped, reordered or sent back in the other direction does not decrypt. After a failure the caller must
 * close the connection.
 */
public final class NoiseTransport implements AutoCloseable {
    private final NoiseCipher sending;
    private final NoiseCipher receiving;
    private final byte[] handshakeHash;
    private boolean closed;

    NoiseTransport(NoiseCipher sending, NoiseCipher receiving, byte[] handshakeHash) {
        this.sending = sending;
        this.receiving = receiving;
        this.handshakeHash = handshakeHash;
    }

    /**
     * Encrypts a message.
     * @param plaintext is the message, at most {@link NoiseHandshake#MAX_MESSAGE} minus 16 bytes.
     * @return the ciphertext, 16 bytes longer.
     * @throws NoiseException if the message is too long or the key is exhausted.
     */
    public synchronized byte[] encrypt(byte[] plaintext) throws NoiseException {
        if (closed) {
            throw new NoiseException("The session is closed.");
        }
        if (plaintext.length > NoiseHandshake.MAX_MESSAGE - NoiseCipher.TAG_BYTES) {
            throw new NoiseException("The message is too long.");
        }
        return sending.encryptWithAd(new byte[0], plaintext);
    }

    /**
     * Decrypts the next message of the other side.
     * @param ciphertext is the message as it came.
     * @return the plaintext.
     * @throws NoiseException if the message is not the next one the other side made.
     */
    public synchronized byte[] decrypt(byte[] ciphertext) throws NoiseException {
        if (closed) {
            throw new NoiseException("The session is closed.");
        }
        if (ciphertext.length > NoiseHandshake.MAX_MESSAGE) {
            throw new NoiseException("The message is too long.");
        }
        return receiving.decryptWithAd(new byte[0], ciphertext);
    }

    /**
     * Gives the hash of the whole handshake, which both sides computed the same way. It identifies this session and is no
     * secret.
     * @return a copy of the hash.
     */
    public byte[] handshakeHash() {
        return handshakeHash.clone();
    }

    @Override
    public synchronized void close() {
        closed = true;
        sending.erase();
        receiving.erase();
    }
}
