package carcassonne.multiplayer.relay;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/**
 * The relay that the game uses when the player has not chosen one: the host name in the file {@code default-relay.txt}
 * next to the game, if the people who made this version of the game have a relay for it. Lines that start with a hash
 * are comments.
 */
public final class DefaultRelay {
    private static final String FILE = "/carcassonne/multiplayer/default-relay.txt";

    private DefaultRelay() {
        // static use only
    }

    /**
     * Gives the host name of the default relay.
     * @return the host name, empty if this version of the game has none.
     */
    public static String get() {
        try (InputStream stream = DefaultRelay.class.getResourceAsStream(FILE)) {
            if (stream == null) {
                return "";
            }
            for (String line : new String(stream.readAllBytes(), StandardCharsets.UTF_8).split("\n")) {
                String host = line.strip();
                if (!host.isEmpty() && !host.startsWith("#")) {
                    return RelayApi.checkHost(host);
                }
            }
        } catch (IOException | IllegalArgumentException exception) {
            return ""; // a broken file means no default
        }
        return "";
    }
}
