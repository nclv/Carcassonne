package carcassonne.multiplayer.relay;

import java.net.URI;
import java.util.Base64;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import carcassonne.multiplayer.RoomId;
import carcassonne.multiplayer.crypto.NoiseHandshake;
import carcassonne.settings.GameSettings;

/**
 * What a remote player needs to join one seat of a game: the relay, the room, the seat and the secret key of the seat.
 * The host gives it to that player and nobody else, because the key is what proves that the player is the right one and
 * what makes the game unreadable for everyone else, including the relay. Written as
 * {@code carcassonne1/<relay>/<room>/<seat>/<key>}.
 */
public final class JoinCode {
    private static final String PREFIX = "carcassonne1/";
    private static final int MAX_LENGTH = 400;
    private static final int KEY_CHARACTERS = 43; // 32 bytes in base64url without padding
    private static final String LABEL = "[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?";
    private static final Pattern HOST = Pattern.compile("(" + LABEL + "(?:\\." + LABEL + ")*)(?::([0-9]{1,5}))?");
    private static final Pattern PARTS = Pattern.compile("carcassonne1/([^/]+)/([^/]+)/([^/]+)/([^/]+)");
    private static final int MAX_PORT = 65_535;

    private final String host;
    private final String roomId;
    private final int seat;
    private final byte[] key;

    /**
     * Creates a join code.
     * @param host is the host name of the relay, with a port only for a relay on the local machine.
     * @param roomId is the id of the room, see {@link RoomId}.
     * @param seat is the number of the player of the seat.
     * @param key is the secret key of the seat, 32 bytes. It is copied.
     * @throws IllegalArgumentException if a part is not valid.
     */
    public JoinCode(String host, String roomId, int seat, byte[] key) {
        this.host = checkedHost(host);
        if (!RoomId.hasShape(roomId)) {
            throw new IllegalArgumentException("The room id is not valid.");
        }
        if (seat < 0 || seat >= GameSettings.MAXIMAL_PLAYERS) {
            throw new IllegalArgumentException("The seat is not valid.");
        }
        if (key.length != NoiseHandshake.PSK_BYTES) {
            throw new IllegalArgumentException("The key has " + NoiseHandshake.PSK_BYTES + " bytes.");
        }
        this.roomId = roomId;
        this.seat = seat;
        this.key = key.clone();
    }

    /**
     * Reads a join code that somebody typed or pasted.
     * @param text is the code, spaces around it are ignored.
     * @return the join code.
     * @throws IllegalArgumentException if it is not a valid join code. The message never contains the key.
     */
    public static JoinCode parse(String text) {
        String code = text == null ? "" : text.strip();
        Matcher parts = PARTS.matcher(code);
        if (code.length() > MAX_LENGTH || !code.startsWith(PREFIX) || !parts.matches()) {
            throw new IllegalArgumentException("This is not a join code.");
        }
        String seatText = parts.group(3);
        if (!seatText.matches("[0-9]")) {
            throw new IllegalArgumentException("The seat is not valid.");
        }
        return new JoinCode(parts.group(1).toLowerCase(Locale.ROOT), parts.group(2), Integer.parseInt(seatText), decodeKey(parts.group(4)));
    }

    /**
     * Gives the text form that {@link #parse} reads. It contains the secret key.
     * @return the join code as text.
     */
    public String format() {
        return PREFIX + host + "/" + roomId + "/" + seat + "/" + keyText();
    }

    /**
     * Gives the address a player connects to.
     * @return a wss address, or ws for a relay on the local machine.
     */
    public URI uri() {
        return uriOf(host, roomId);
    }

    /**
     * Gives the address a player connects to for a room.
     * @param host is the host name of the relay.
     * @param roomId is the id of the room.
     * @return a wss address, or ws for a relay on the local machine.
     */
    static URI uriOf(String host, String roomId) {
        return URI.create((isLocal(host) ? "ws://" : "wss://") + host + "/ws/" + roomId);
    }

    /**
     * Gives the host name of the relay, and its port if it has one.
     * @return the host.
     */
    public String host() {
        return host;
    }

    /**
     * Gives the id of the room.
     * @return the room id.
     */
    public String roomId() {
        return roomId;
    }

    /**
     * Gives the number of the player of the seat.
     * @return the seat.
     */
    public int seat() {
        return seat;
    }

    /**
     * Gives the secret key of the seat.
     * @return a copy of the 32 bytes.
     */
    public byte[] key() {
        return key.clone();
    }

    /**
     * Gives the key as the join token of the host session, which is the same secret.
     * @return the key in base64url.
     */
    public String keyText() {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(key);
    }

    @Override
    public String toString() {
        return "JoinCode[" + host + ", seat " + seat + "]"; // never the key
    }

    static boolean isLocal(String host) {
        return host.equals("localhost") || host.startsWith("localhost:");
    }

    /**
     * Checks the host name of a relay, with the port that only a relay on the local machine may have.
     * @param host is the host name as typed, which is cleaned of spaces and capital letters.
     * @return the host name in its standard form.
     * @throws IllegalArgumentException if it is not valid.
     */
    static String checkHost(String host) {
        return checkedHost(host.strip().toLowerCase(Locale.ROOT));
    }

    private static String checkedHost(String host) {
        Matcher matcher = HOST.matcher(host);
        if (host.length() > 260 || !matcher.matches()) {
            throw new IllegalArgumentException("The relay address is not valid.");
        }
        String name = matcher.group(1);
        boolean local = name.equals("localhost");
        if (!local && !name.contains(".")) {
            throw new IllegalArgumentException("The relay address is not valid.");
        }
        if (name.matches(".*\\.[0-9]+")) {
            throw new IllegalArgumentException("A relay is reached by its name, not by an address.");
        }
        if (matcher.group(2) != null && (!local || Integer.parseInt(matcher.group(2)) > MAX_PORT)) {
            throw new IllegalArgumentException("Only a relay on the local machine has a port.");
        }
        return host;
    }

    private static byte[] decodeKey(String text) {
        if (text.length() != KEY_CHARACTERS) {
            throw new IllegalArgumentException("The key is not valid.");
        }
        try {
            byte[] bytes = Base64.getUrlDecoder().decode(text);
            if (!Base64.getUrlEncoder().withoutPadding().encodeToString(bytes).equals(text)) {
                throw new IllegalArgumentException("The key is not valid.");
            }
            return bytes;
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("The key is not valid.");
        }
    }
}
