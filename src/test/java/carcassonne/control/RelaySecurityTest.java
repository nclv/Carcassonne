package carcassonne.control;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.WebSocket;
import java.net.http.WebSocketHandshakeException;
import java.nio.ByteBuffer;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import carcassonne.multiplayer.relay.RelayApi;

/**
 * Tries to get around the access control of a running relay with raw WebSocket connections, the way a stranger would: a
 * forged role header, other authorization schemes, changed room ids and paths, too many guests, and lines that look
 * like the commands of the host. It only runs when {@code CARCASSONNE_RELAY_HOST} and {@code CARCASSONNE_RELAY_KEY} are
 * set, like {@link RelayEndToEndTest}. Only rooms with a fresh id are used and they end with the test.
 */
@EnabledIfEnvironmentVariable(named = "CARCASSONNE_RELAY_HOST", matches = ".+")
class RelaySecurityTest {
    private static final String RELAY = System.getenv("CARCASSONNE_RELAY_HOST");
    private static final String ACCESS_KEY = System.getenv("CARCASSONNE_RELAY_KEY");
    private static final Duration TIMEOUT = Duration.ofSeconds(10);
    private static final int MAX_GUESTS = 4;
    private static final int RELAY_LINE_LIMIT = 11_000;
    private static final int BURST_LIMIT = 60;

    private final HttpClient client = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build();
    private final List<Raw> connections = new ArrayList<>();
    private String room;
    private String token;

    @BeforeEach
    void makeRoom() throws Exception {
        RelayApi.Room created = RelayApi.createRoom(RELAY, ACCESS_KEY);
        room = created.roomId();
        token = created.hostToken();
    }

    @AfterEach
    void tearDown() {
        for (Raw raw : connections) {
            raw.socket.abort();
        }
    }

    /** A raw connection that remembers what it received and how it was closed. */
    private static final class Raw implements WebSocket.Listener {
        final BlockingQueue<String> lines = new LinkedBlockingQueue<>();
        final StringBuilder partial = new StringBuilder();
        volatile int closeCode = -1;
        WebSocket socket;

        @Override
        public void onOpen(WebSocket webSocket) {
            webSocket.request(1);
        }

        @Override
        public CompletionStage<?> onText(WebSocket webSocket, CharSequence data, boolean last) {
            partial.append(data);
            if (last) {
                lines.add(partial.toString());
                partial.setLength(0);
            }
            webSocket.request(1);
            return null;
        }

        @Override
        public CompletionStage<?> onClose(WebSocket webSocket, int statusCode, String reason) {
            closeCode = statusCode;
            return null;
        }

        @Override
        public void onError(WebSocket webSocket, Throwable error) {
            closeCode = 0;
        }

        String next() throws InterruptedException {
            return lines.poll(TIMEOUT.toSeconds(), TimeUnit.SECONDS);
        }

        boolean isClosed() {
            return closeCode != -1;
        }
    }

    private URI uri(String path) {
        boolean local = RELAY.startsWith("localhost");
        return URI.create((local ? "ws://" : "wss://") + RELAY + path);
    }

    private static boolean waitUntil(BooleanSupplier condition) throws InterruptedException {
        long end = System.nanoTime() + TIMEOUT.toNanos();
        while (!condition.getAsBoolean() && System.nanoTime() < end) {
            Thread.sleep(10);
        }
        return condition.getAsBoolean();
    }

    /** Opens a connection and returns it, or returns the HTTP status that refused it as a negative number. */
    private Object attempt(String path, String... headers) throws Exception {
        WebSocket.Builder builder = client.newWebSocketBuilder().connectTimeout(TIMEOUT);
        for (int i = 0; i < headers.length; i += 2) {
            builder.header(headers[i], headers[i + 1]);
        }
        Raw raw = new Raw();
        try {
            raw.socket = builder.buildAsync(uri(path), raw).get(TIMEOUT.toSeconds(), TimeUnit.SECONDS);
        } catch (ExecutionException exception) {
            if (exception.getCause() instanceof WebSocketHandshakeException handshake) {
                return -handshake.getResponse().statusCode();
            }
            throw exception;
        }
        connections.add(raw);
        return raw;
    }

    private Raw connect(String path, String... headers) throws Exception {
        Object result = attempt(path, headers);
        assertTrue(result instanceof Raw, "refused with status " + result);
        return (Raw) result;
    }

    private int refusedStatus(String path, String... headers) throws Exception {
        Object result = attempt(path, headers);
        assertFalse(result instanceof Raw, "the relay accepted " + path + " with " + List.of(headers));
        return -(Integer) result;
    }

    private Raw host() throws Exception {
        return connect("/ws/" + room, "Authorization", "Bearer " + token);
    }

    @Test
    @DisplayName("A guest cannot take the host role with a header of its own, whether or not a host is there")
    void testForgedRoleHeader() throws Exception {
        assertEquals(404, refusedStatus("/ws/" + room, "X-Role", "host"), "without a host the forged guest is still only a guest");
        Raw host = host();
        Raw guest = connect("/ws/" + room, "X-Role", "host");
        assertEquals("+ 1", host.next(), "the relay made it a guest, a second host would have been refused as taken");
        guest.socket.sendText("hello", true).get();
        assertEquals("c 1 hello", host.next());
        assertFalse(host.isClosed());
    }

    @Test
    @DisplayName("Anything but the exact access key as a bearer token is refused, even though the room id is right")
    void testAuthorization() throws Exception {
        String[] wrong = {"Bearer " + token.toUpperCase() + "x", "Bearer " + token + "x", "Bearer " + token.substring(1), "Bearer ", "Bearer",
                "bearer " + token, "Basic " + token, "Token " + token, token, "Bearer  " + token, "Bearer " + token + "~"};
        for (int i = 0; i < wrong.length; i++) {
            assertEquals(404, refusedStatus("/ws/" + room, "Authorization", wrong[i]), "variant " + i);
        }
        assertEquals(404, refusedStatus("/ws/" + room, "Authorization", "Bearer " + room), "a room id is not the host token");
        RelayApi.Room other = RelayApi.createRoom(RELAY, ACCESS_KEY);
        assertEquals(404, refusedStatus("/ws/" + room, "Authorization", "Bearer " + other.hostToken()), "the token of another room");
    }

    @Test
    @DisplayName("Changed room ids and other paths never reach a room")
    void testPaths() throws Exception {
        String[] paths = {"/ws/" + other(room.charAt(0)) + room.substring(1),
                "/ws/" + room.substring(0, room.length() - 1) + other(room.charAt(room.length() - 1)), "/ws/" + room.substring(1),
                "/ws/" + room + "A", "/ws/" + room + "/", "/ws/" + room + "/extra", "//ws/" + room, "/ws//" + room, "/WS/" + room,
                "/ws/%41" + room.substring(1), "/ws/" + room + "%00", "/ws/", "/ws", "/", "/admin", "/ws/" + "A".repeat(64), "/ws/" + "-".repeat(64)};
        for (String path : paths) {
            assertTrue(notFound(refusedStatus(path, "Authorization", "Bearer " + token), path), path);
            assertTrue(notFound(refusedStatus(path), path), path);
        }
    }

    // the Cloudflare edge turns away some malformed paths (an encoded null or slash) with 400 before the Worker runs
    private static boolean notFound(int status, String path) {
        return status == 404 || status == 400 && (path.contains("%00") || path.contains("%2f"));
    }

    private static char other(char character) {
        return character == 'A' ? 'B' : 'A';
    }

    @Test
    @DisplayName("Requests that are not a WebSocket upgrade get no room, and the answer does not tell a real room from a made-up one")
    void testNotAnUpgrade() throws Exception {
        String base = (RELAY.startsWith("localhost") ? "http://" : "https://") + RELAY;
        HttpResponse<String> get = client.send(HttpRequest.newBuilder(URI.create(base + "/ws/" + room)).build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(426, get.statusCode());
        HttpResponse<String> post = client.send(
                HttpRequest.newBuilder(URI.create(base + "/ws/" + room)).POST(HttpRequest.BodyPublishers.ofString("x")).build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(404, post.statusCode());
        HttpResponse<String> other = client.send(HttpRequest.newBuilder(URI.create(base + "/ws/" + "A".repeat(64))).build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(426, other.statusCode(), "the same answer for a room id that was not made with the key, so it is no oracle");
        assertFalse(get.body().contains(token) || other.body().contains(token));
    }

    @Test
    @DisplayName("The routes that make rooms and register or find codes only do what they should")
    void testApiRoutes() throws Exception {
        String base = (RELAY.startsWith("localhost") ? "http://" : "https://") + RELAY;
        HttpRequest.Builder register = HttpRequest.newBuilder(URI.create(base + "/codes"))
                .POST(HttpRequest.BodyPublishers.ofString(room + "\nabc-def-ghi\n"));
        assertEquals(404, client.send(register.build(), HttpResponse.BodyHandlers.ofString()).statusCode(), "no token");
        assertEquals(404, client.send(register.header("Authorization", "Bearer " + room).build(), HttpResponse.BodyHandlers.ofString()).statusCode(),
                "not a token");
        RelayApi.Room other = RelayApi.createRoom(RELAY, ACCESS_KEY);
        HttpRequest foreign = HttpRequest.newBuilder(URI.create(base + "/codes")).header("Authorization", "Bearer " + other.hostToken())
                .POST(HttpRequest.BodyPublishers.ofString(room + "\nabc-def-ghi\n")).build();
        assertEquals(404, client.send(foreign, HttpResponse.BodyHandlers.ofString()).statusCode(), "the token of another room");
        HttpRequest malformed = HttpRequest.newBuilder(URI.create(base + "/codes")).header("Authorization", "Bearer " + token)
                .POST(HttpRequest.BodyPublishers.ofString(room + "\nNot A Code\n")).build();
        assertEquals(400, client.send(malformed, HttpResponse.BodyHandlers.ofString()).statusCode(), "a code with the wrong shape");
        HttpRequest huge = HttpRequest.newBuilder(URI.create(base + "/codes")).header("Authorization", "Bearer " + token)
                .POST(HttpRequest.BodyPublishers.ofString(room + "\n" + "abc-def-ghi\n".repeat(200))).build();
        assertEquals(404, client.send(huge, HttpResponse.BodyHandlers.ofString()).statusCode(), "a body that is too long");
        for (String path : new String[] {"/rooms", "/codes", "/resolve/abc-def-ghi"}) {
            assertEquals(404, client.send(HttpRequest.newBuilder(URI.create(base + path)).PUT(HttpRequest.BodyPublishers.ofString("x")).build(),
                    HttpResponse.BodyHandlers.ofString()).statusCode(), "PUT " + path);
        }
        assertEquals(404,
                client.send(HttpRequest.newBuilder(URI.create(base + "/rooms")).GET().build(), HttpResponse.BodyHandlers.ofString()).statusCode(),
                "GET /rooms");
        for (String path : new String[] {"/resolve/abc-def-ghi", "/resolve/ABC-DEF-GHI", "/resolve/abc", "/resolve/abc-def-ghi/",
                "/resolve/..%2f..%2frooms", "/resolve/"}) {
            assertTrue(notFound(
                    client.send(HttpRequest.newBuilder(URI.create(base + path)).GET().build(), HttpResponse.BodyHandlers.ofString()).statusCode(),
                    path), path);
        }
        HttpResponse<String> made = client.send(HttpRequest.newBuilder(URI.create(base + "/rooms")).POST(HttpRequest.BodyPublishers.noBody()).build(),
                HttpResponse.BodyHandlers.ofString());
        if (ACCESS_KEY == null) {
            assertEquals(200, made.statusCode());
            assertTrue(made.body().strip().split("\n").length == 2 && made.body().strip().split("\n")[0].length() == 64, "a room id and a token");
        } else {
            assertEquals(401, made.statusCode(), "a relay with an access key makes no room for those who show none");
        }
    }

    @Test
    @DisplayName("A room takes four guests, the fifth is turned away, and a guest that left frees its place")
    void testGuestLimit() throws Exception {
        Raw host = host();
        List<Raw> guests = new ArrayList<>();
        for (int i = 1; i <= MAX_GUESTS; i++) {
            guests.add(connect("/ws/" + room));
            assertEquals("+ " + i, host.next());
        }
        assertEquals(503, refusedStatus("/ws/" + room));
        guests.get(1).socket.sendClose(1000, "bye").get();
        assertEquals("- 2", host.next());
        Raw replacement = connect("/ws/" + room);
        assertEquals("+ 2", host.next());
        assertFalse(replacement.isClosed());
    }

    @Test
    @DisplayName("A second host is refused and the first one keeps the room")
    void testSecondHost() throws Exception {
        Raw host = host();
        assertEquals(409, refusedStatus("/ws/" + room, "Authorization", "Bearer " + token));
        Raw guest = connect("/ws/" + room);
        assertEquals("+ 1", host.next());
        assertFalse(guest.isClosed());
    }

    @Test
    @DisplayName("Lines of a guest that look like commands of the host are only passed on as text of that guest")
    void testGuestCannotCommand() throws Exception {
        Raw host = host();
        Raw first = connect("/ws/" + room);
        assertEquals("+ 1", host.next());
        Raw second = connect("/ws/" + room);
        assertEquals("+ 2", host.next());
        first.socket.sendText("x 2", true).get();
        assertEquals("c 1 x 2", host.next());
        first.socket.sendText("c 2 pretending to be the host", true).get();
        assertEquals("c 1 c 2 pretending to be the host", host.next());
        first.socket.sendText("+ 3", true).get();
        assertEquals("c 1 + 3", host.next());
        assertEquals(null, second.lines.poll(500, TimeUnit.MILLISECONDS), "the other guest received nothing");
        assertFalse(second.isClosed());
        assertFalse(first.isClosed());
    }

    @Test
    @DisplayName("A guest only talks to the host: what the host sends to one seat reaches only that seat")
    void testHostAddressesOneGuest() throws Exception {
        Raw host = host();
        Raw first = connect("/ws/" + room);
        assertEquals("+ 1", host.next());
        Raw second = connect("/ws/" + room);
        assertEquals("+ 2", host.next());
        host.socket.sendText("c 2 only for two", true).get();
        assertEquals("only for two", second.next());
        assertEquals(null, first.lines.poll(500, TimeUnit.MILLISECONDS));
        host.socket.sendText("c 9 nobody", true).get();
        assertFalse(host.isClosed(), "a seat that does not exist is ignored");
    }

    @Test
    @DisplayName("Binary messages, control characters, non-ASCII text and too long messages close the connection of the sender only")
    void testInvalidMessages() throws Exception {
        Raw host = host();
        Raw other = connect("/ws/" + room);
        assertEquals("+ 1", host.next());
        Raw binary = connect("/ws/" + room);
        assertEquals("+ 2", host.next());
        binary.socket.sendBinary(ByteBuffer.wrap(new byte[] {1, 2, 3}), true).get();
        assertTrue(waitUntil(binary::isClosed), "binary");
        assertEquals(1003, binary.closeCode);
        assertEquals("- 2", host.next());
        assertInvalid("control\u0007character");
        assertInvalid("line\nbreak");
        assertInvalid("\u00e9t\u00e9");
        assertInvalid("x".repeat(RELAY_LINE_LIMIT + 1));
        assertFalse(host.isClosed());
        assertFalse(other.isClosed());
    }

    private void assertInvalid(String text) throws Exception {
        Raw guest = connect("/ws/" + room);
        guest.socket.sendText(text, true).get();
        assertTrue(waitUntil(guest::isClosed), "not closed: " + text.length() + " characters");
        assertTrue(guest.closeCode == 1008 || guest.closeCode == 1009, "code " + guest.closeCode);
    }

    @Test
    @DisplayName("A guest that sends far more messages than a game needs is cut off, and the host and the other guests go on")
    void testFlood() throws Exception {
        Raw host = host();
        Raw flooder = connect("/ws/" + room);
        assertEquals("+ 1", host.next());
        Raw calm = connect("/ws/" + room);
        assertEquals("+ 2", host.next());
        for (int i = 0; i < BURST_LIMIT * 3 && !flooder.isClosed(); i++) {
            try {
                flooder.socket.sendText("m" + i, true).get(2, TimeUnit.SECONDS);
            } catch (ExecutionException | java.util.concurrent.TimeoutException exception) {
                break; // the relay closed the connection while sending
            }
        }
        assertTrue(waitUntil(flooder::isClosed), "the flooder was not cut off");
        assertEquals(1008, flooder.closeCode);
        calm.socket.sendText("still here", true).get();
        String line;
        do {
            line = host.next();
            assertNotNull(line, "the host stopped receiving");
        } while (!line.equals("c 2 still here"));
        assertFalse(host.isClosed());
        assertFalse(calm.isClosed());
    }

    @Test
    @DisplayName("When the host leaves, the room ends: the guests are closed and nobody can join a room without a host")
    void testRoomEndsWithHost() throws Exception {
        Raw host = host();
        Raw guest = connect("/ws/" + room);
        assertEquals("+ 1", host.next());
        host.socket.sendClose(1000, "done").get();
        assertTrue(waitUntil(guest::isClosed), "the guest stays in a room without a host");
        assertEquals(404, refusedStatus("/ws/" + room));
    }
}
