package carcassonne.multiplayer;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.regex.Pattern;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * The id of a room on the relay: 16 random bytes followed by the HMAC-SHA256 of {@code "room:"} and those bytes,
 * written as 64 characters of base64url. Only a holder of the access key can make one, which lets the relay refuse
 * everybody else without waking a room. The relay checks it the same way (see {@code relay/src/room-id.js}).
 */
public final class RoomId {
    /** The number of characters of every room id. */
    public static final int LENGTH = 64;
    private static final int NONCE_BYTES = 16;
    private static final String HMAC = "HmacSHA256";
    private static final byte[] PREFIX = "room:".getBytes(StandardCharsets.US_ASCII);
    private static final Pattern SHAPE = Pattern.compile("[A-Za-z0-9_-]{" + LENGTH + "}");
    private static final SecureRandom RANDOM = new SecureRandom();

    private RoomId() {
        // static use only
    }

    /**
     * Makes a new room id.
     * @param accessKey is the secret of the relay.
     * @return the id, valid only for this key.
     */
    public static String create(String accessKey) {
        byte[] nonce = new byte[NONCE_BYTES];
        RANDOM.nextBytes(nonce);
        return create(accessKey, nonce);
    }

    /**
     * Makes the room id of a given nonce. Only for tests, a real nonce must come from {@link #create(String)}.
     * @param accessKey is the secret of the relay.
     * @param nonce is the 16 bytes that make the id unique.
     * @return the id.
     */
    static String create(String accessKey, byte[] nonce) {
        if (nonce.length != NONCE_BYTES) {
            throw new IllegalArgumentException("A nonce has " + NONCE_BYTES + " bytes.");
        }
        byte[] message = new byte[PREFIX.length + NONCE_BYTES];
        System.arraycopy(PREFIX, 0, message, 0, PREFIX.length);
        System.arraycopy(nonce, 0, message, PREFIX.length, NONCE_BYTES);
        byte[] tag = hmac(accessKey, message);
        byte[] id = new byte[NONCE_BYTES + tag.length];
        System.arraycopy(nonce, 0, id, 0, NONCE_BYTES);
        System.arraycopy(tag, 0, id, NONCE_BYTES, tag.length);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(id);
    }

    /**
     * Checks that a text has the shape of a room id. It does not prove that the relay will accept it, only the relay can do
     * that.
     * @param text is the text to check.
     * @return true if it has the shape.
     */
    public static boolean hasShape(String text) {
        return text != null && SHAPE.matcher(text).matches();
    }

    private static byte[] hmac(String accessKey, byte[] message) {
        try {
            Mac mac = Mac.getInstance(HMAC);
            mac.init(new SecretKeySpec(accessKey.getBytes(StandardCharsets.UTF_8), HMAC));
            return mac.doFinal(message);
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("HMAC-SHA256 is not available.", exception);
        }
    }
}
