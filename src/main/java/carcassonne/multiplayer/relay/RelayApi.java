package carcassonne.multiplayer.relay;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

import carcassonne.multiplayer.RoomId;

/**
 * The few calls to the relay that are not the WebSocket of a game: making a room, registering the short codes of its
 * invitations, and finding the room of a code. Every answer is a few lines of plain text, and anything unexpected is a
 * {@link RelayException}.
 */
public final class RelayApi {
    /** A room that the relay made, for the host. */
    public record Room(String roomId, String hostToken) {
        @Override
        public String toString() {
            return "Room[" + roomId.substring(0, 6) + "...]"; // never the token
        }
    }

    /** Tells why a call to the relay failed. */
    public static final class RelayException extends IOException {
        private static final long serialVersionUID = 6014731192870152001L;

        /** The reasons that the user interface can tell apart. */
        public enum Kind {
            /** The relay could not be reached or did not answer in time. */
            UNREACHABLE,
            /** The relay only makes rooms for those who show its access key. */
            KEY_REQUIRED,
            /** The relay is asked too often and says to wait. */
            BUSY,
            /** The code is already used by another room. */
            TAKEN,
            /** No room has this code, or it is too old. */
            NOT_FOUND,
            /** The relay answered, but not as a relay does. */
            REJECTED
        }

        private final Kind kind;

        RelayException(Kind kind, String message, Throwable cause) {
            super(message, cause);
            this.kind = kind;
        }

        /**
         * Tells why the call failed.
         * @return the reason.
         */
        public Kind kind() {
            return kind;
        }
    }

    private static final Duration TIMEOUT = Duration.ofSeconds(10);
    // a descriptive agent: the Cloudflare network refuses some default library agents on workers.dev addresses
    static final String USER_AGENT = "Carcassonne-multiplayer/1";
    private static final int MAX_ANSWER = 512;
    private static final Pattern TOKEN = Pattern.compile("[A-Za-z0-9_-]{43}");
    private static final HttpClient CLIENT = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).connectTimeout(TIMEOUT).build();

    private RelayApi() {
        // static use only
    }

    /**
     * Makes a room on the relay.
     * @param relayHost is the host name of the relay.
     * @param accessKey is the access key, for a relay that asks for one, otherwise null or empty.
     * @return the room, with the token that makes its creator the host.
     * @throws RelayException if the relay refused or could not be reached.
     * @throws IllegalArgumentException if the host name is not valid.
     */
    public static Room createRoom(String relayHost, String accessKey) throws RelayException {
        HttpRequest.Builder request = HttpRequest.newBuilder(uri(relayHost, "/rooms")).timeout(TIMEOUT).header("User-Agent", USER_AGENT)
                .POST(HttpRequest.BodyPublishers.noBody());
        if (accessKey != null && !accessKey.isEmpty()) {
            request.header("Authorization", "Bearer " + accessKey);
        }
        String[] lines = answer(request.build(), 200).strip().split("\n");
        if (lines.length != 2 || !RoomId.hasShape(lines[0]) || !TOKEN.matcher(lines[1]).matches()) {
            throw new RelayException(RelayException.Kind.REJECTED, "The relay did not answer as a relay does.", null);
        }
        return new Room(lines[0], lines[1]);
    }

    /**
     * Registers the invitation codes of a room, so that players can find it with them.
     * @param relayHost is the host name of the relay.
     * @param room is the room, with the token of its host.
     * @param codes are the codes in their standard form.
     * @throws RelayException if a code is used already ({@link RelayException.Kind#TAKEN}), or the relay refused.
     */
    public static void registerCodes(String relayHost, Room room, List<String> codes) throws RelayException {
        String body = room.roomId() + "\n" + String.join("\n", codes) + "\n";
        HttpRequest request = HttpRequest.newBuilder(uri(relayHost, "/codes")).timeout(TIMEOUT).header("User-Agent", USER_AGENT)
                .header("Authorization", "Bearer " + room.hostToken()).POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.US_ASCII))
                .build();
        answer(request, 200);
    }

    /**
     * Finds the room of an invitation code.
     * @param relayHost is the host name of the relay.
     * @param code is the code in its standard form.
     * @return the id of the room, empty if no room has this code.
     * @throws RelayException if the relay could not be reached or refused.
     */
    public static Optional<String> resolve(String relayHost, String code) throws RelayException {
        HttpRequest request = HttpRequest.newBuilder(uri(relayHost, "/resolve/" + code)).timeout(TIMEOUT).header("User-Agent", USER_AGENT).GET()
                .build();
        try {
            String roomId = answer(request, 200).strip();
            if (!RoomId.hasShape(roomId)) {
                throw new RelayException(RelayException.Kind.REJECTED, "The relay did not answer as a relay does.", null);
            }
            return Optional.of(roomId);
        } catch (RelayException exception) {
            if (exception.getMessage().equals("404")) {
                return Optional.empty();
            }
            throw exception;
        }
    }

    /**
     * Checks the host name of a relay as typed.
     * @param relayHost is the host name, with a port only for a relay on the local machine.
     * @return the host name in its standard form.
     * @throws IllegalArgumentException if it is not valid.
     */
    public static String checkHost(String relayHost) {
        return JoinCode.checkHost(relayHost);
    }

    private static URI uri(String relayHost, String path) {
        String host = JoinCode.checkHost(relayHost);
        return URI.create((JoinCode.isLocal(host) ? "http://" : "https://") + host + path);
    }

    // sends the request and gives the text of the answer if the status is the expected one
    private static String answer(HttpRequest request, int expected) throws RelayException {
        HttpResponse<String> response;
        try {
            response = CLIENT.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.US_ASCII));
        } catch (IOException exception) {
            throw new RelayException(RelayException.Kind.UNREACHABLE, "The relay could not be reached.", exception);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new RelayException(RelayException.Kind.UNREACHABLE, "Interrupted.", exception);
        }
        int status = response.statusCode();
        if (status == expected && response.body().length() <= MAX_ANSWER) {
            return response.body();
        }
        RelayException.Kind kind = switch (status) {
            case 401 -> RelayException.Kind.KEY_REQUIRED;
            case 429 -> RelayException.Kind.BUSY;
            case 409 -> RelayException.Kind.TAKEN;
            default -> RelayException.Kind.REJECTED;
        };
        throw new RelayException(kind, Integer.toString(status), null);
    }
}
