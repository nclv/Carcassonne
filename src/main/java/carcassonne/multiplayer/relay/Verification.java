package carcassonne.multiplayer.relay;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.List;

/**
 * The words that a host and a player compare before the host lets the player in. Both compute them from the hash of
 * their handshake, so they are the same only if nobody sits between them and changed the messages. Someone in the
 * middle can only make them match by trying about 2^30 random keys within the seconds that both sides wait, which is
 * out of reach of a casual attacker and not of one with a lot of hardware, so more words make a stronger check.
 */
public final class Verification {
    /** How many words are compared. */
    public static final int WORDS = 3;
    private static final String LABEL = "carcassonne/verification/1";

    private Verification() {
        // static use only
    }

    /**
     * Gives the words for the hash of a handshake.
     * @param handshakeHash is the hash of the handshake, which both sides have.
     * @return the words, separated by spaces.
     */
    public static String words(byte[] handshakeHash) {
        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is part of every Java.", exception);
        }
        digest.update(LABEL.getBytes(StandardCharsets.US_ASCII));
        byte[] bytes = digest.digest(handshakeHash);
        long bits = 0;
        for (int i = 0; i < 4; i++) {
            bits = bits << 8 | bytes[i] & 0xFF;
        }
        List<String> words = new ArrayList<>();
        for (int i = 0; i < WORDS; i++) {
            words.add(WordList.word((int) (bits >> WordList.BITS * i) & WordList.SIZE - 1));
        }
        return String.join(" ", words);
    }
}
