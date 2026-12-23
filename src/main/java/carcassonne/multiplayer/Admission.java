package carcassonne.multiplayer;

import java.util.List;
import java.util.Optional;

/**
 * The few lines that a player and a host exchange, inside the encrypted connection, before the host lets the player in
 * with an invitation code: the player asks to join with the code and a name, and the host answers with the token of the
 * seat or refuses. After the token, the normal introduction of the game follows on the same connection.
 */
public final class Admission {
    /** The longest name of a player, in characters. */
    public static final int MAX_NAME_LENGTH = 24;
    private static final String VISIT = "visit";
    private static final String APPROVED = "approved";
    private static final String DENIED = "denied";
    private static final int VERSION = 1;
    private static final int MAX_CODE_LENGTH = 40;
    private static final int MAX_TOKEN_LENGTH = 128;

    /**
     * What a player asks for.
     * @param code is the invitation code in its standard form.
     * @param name is the clean name that the player chose, possibly empty.
     */
    public record Request(String code, String name) {
    }

    private Admission() {
        // static use only
    }

    /**
     * Writes the request of a player.
     * @param code is the invitation code.
     * @param name is the name of the player, which is cleaned and cut.
     * @return the line.
     */
    public static String request(String code, String name) {
        return Wire.join(List.of(VISIT, VERSION, code, cleanName(name)));
    }

    /**
     * Reads the request of a player, on the host.
     * @param line is the line.
     * @return the request.
     * @throws ProtocolException if the line is not a request.
     */
    public static Request parseRequest(String line) {
        Fields fields = new Fields(line);
        if (!VISIT.equals(fields.command())) {
            throw new ProtocolException("Not a request to join.");
        }
        if (fields.integer(VERSION, VERSION) != VERSION) {
            throw new ProtocolException("Unknown version.");
        }
        String code = fields.text(1, MAX_CODE_LENGTH);
        String name = cleanName(fields.text(0, MAX_NAME_LENGTH * 4));
        fields.finish();
        return new Request(code, name);
    }

    /**
     * Writes the answer that lets a player in.
     * @param token is the secret token of the seat.
     * @return the line.
     */
    public static String approved(String token) {
        return Wire.join(List.of(APPROVED, token));
    }

    /**
     * Writes the answer that refuses a player.
     * @return the line.
     */
    public static String denied() {
        return DENIED;
    }

    /**
     * Reads the answer of the host, on the player.
     * @param line is the line.
     * @return the token if the host let the player in, empty if the host refused.
     * @throws ProtocolException if the line is not an answer.
     */
    public static Optional<String> parseAnswer(String line) {
        Fields fields = new Fields(line);
        String command = fields.command();
        if (DENIED.equals(command)) {
            fields.finish();
            return Optional.empty();
        }
        if (!APPROVED.equals(command)) {
            throw new ProtocolException("Not an answer.");
        }
        String token = fields.text(1, MAX_TOKEN_LENGTH);
        fields.finish();
        return Optional.of(token);
    }

    /**
     * Cleans the name of a player: no control or invisible characters, spaces trimmed, at most {@link #MAX_NAME_LENGTH}
     * characters.
     * @param name is the name as typed.
     * @return the clean name, empty if nothing is left.
     */
    public static String cleanName(String name) {
        String clean = Plain.line(name);
        return clean.codePointCount(0, clean.length()) <= MAX_NAME_LENGTH ? clean
                : clean.substring(0, clean.offsetByCodePoints(0, MAX_NAME_LENGTH)).strip();
    }
}
