package carcassonne.multiplayer.relay;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.URI;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import carcassonne.multiplayer.LinkListener;
import carcassonne.testutils.TestWebSocketServer;

/**
 * Tests the WebSocket link against a real WebSocket server on the local machine.
 */
class WebSocketLinkTest {
    private static final Duration TIMEOUT = Duration.ofSeconds(5);

    private TestWebSocketServer server;
    private final List<String> lines = Collections.synchronizedList(new ArrayList<>());
    private final AtomicInteger closes = new AtomicInteger();
    private final LinkListener listener = new LinkListener() {
        @Override
        public void onLine(String line) {
            lines.add(line);
        }

        @Override
        public void onClose() {
            closes.incrementAndGet();
        }
    };

    @BeforeEach
    void setUp() throws IOException {
        server = TestWebSocketServer.start();
    }

    @AfterEach
    void tearDown() throws IOException {
        server.close();
    }

    private WebSocketLink connect(String bearer) {
        return WebSocketLink.connect(URI.create("ws://localhost:" + server.port() + "/ws/room"), bearer, TIMEOUT);
    }

    private static void waitFor(BooleanSupplier condition) throws InterruptedException {
        for (int i = 0; i < 250 && !condition.getAsBoolean(); i++) {
            Thread.sleep(20);
        }
        assertTrue(condition.getAsBoolean(), "timed out");
    }

    @Test
    @DisplayName("The bearer secret goes in the Authorization header and nowhere in the address")
    void testAuthorizationHeader() throws Exception {
        WebSocketLink host = connect("the-secret");
        host.listen(listener);
        waitFor(server::isOpen);
        assertEquals("Bearer the-secret", server.header("authorization"));
        assertEquals("/ws/room", server.path());
        host.close();
        waitFor(() -> closes.get() == 1);
    }

    @Test
    @DisplayName("A guest sends no Authorization header")
    void testNoAuthorizationHeader() throws Exception {
        WebSocketLink guest = connect(null);
        guest.listen(listener);
        waitFor(server::isOpen);
        assertNull(server.header("authorization"));
        guest.close();
        waitFor(() -> closes.get() == 1);
    }

    @Test
    @DisplayName("Lines sent before the connection is open arrive in order")
    void testQueuedLines() throws Exception {
        WebSocketLink link = connect(null);
        link.listen(listener);
        for (int i = 0; i < 100; i++) {
            link.send("line " + i);
        }
        waitFor(() -> server.received().size() == 100);
        for (int i = 0; i < 100; i++) {
            assertEquals("line " + i, server.received().get(i));
        }
        link.close();
        waitFor(() -> closes.get() == 1);
    }

    @Test
    @DisplayName("Lines from the server arrive in order, also when they were sent in pieces")
    void testReceive() throws Exception {
        WebSocketLink link = connect(null);
        link.listen(listener);
        waitFor(server::isOpen);
        server.sendText("one");
        server.sendFragmented("tw", "o ", "parts");
        server.sendText("three");
        waitFor(() -> lines.size() == 3);
        assertEquals(List.of("one", "two parts", "three"), lines);
        link.close();
        waitFor(() -> closes.get() == 1);
    }

    @Test
    @DisplayName("Nothing is delivered before a listener is set, and then everything is, in order")
    void testNoDeliveryWithoutListener() throws Exception {
        WebSocketLink link = connect(null);
        waitFor(server::isOpen);
        server.sendText("early one");
        server.sendText("early two");
        Thread.sleep(300);
        assertTrue(lines.isEmpty());
        link.listen(listener);
        waitFor(() -> lines.size() == 2);
        assertEquals(List.of("early one", "early two"), lines);
        link.close();
        waitFor(() -> closes.get() == 1);
    }

    @Test
    @DisplayName("A message that is too long ends the link")
    void testTooLong() throws Exception {
        WebSocketLink link = connect(null);
        link.listen(listener);
        waitFor(server::isOpen);
        server.sendText("x".repeat(WebSocketLink.MAX_MESSAGE));
        waitFor(() -> lines.size() == 1);
        server.sendFragmented("y".repeat(WebSocketLink.MAX_MESSAGE), "z");
        waitFor(() -> closes.get() == 1);
        assertEquals(1, lines.size());
    }

    @Test
    @DisplayName("A binary message ends the link")
    void testBinary() throws Exception {
        WebSocketLink link = connect(null);
        link.listen(listener);
        waitFor(server::isOpen);
        server.sendBinary(new byte[] {1, 2, 3});
        waitFor(() -> closes.get() == 1);
        assertTrue(lines.isEmpty());
    }

    @Test
    @DisplayName("When the server closes, the link ends once, and sending afterwards does nothing")
    void testServerCloses() throws Exception {
        WebSocketLink link = connect(null);
        link.listen(listener);
        waitFor(server::isOpen);
        server.sendClose();
        waitFor(() -> closes.get() == 1);
        link.send("late");
        link.close();
        Thread.sleep(200);
        assertEquals(1, closes.get());
        assertFalse(server.received().contains("late"));
    }

    @Test
    @DisplayName("A cut connection ends the link")
    void testCut() throws Exception {
        WebSocketLink link = connect(null);
        link.listen(listener);
        waitFor(server::isOpen);
        server.cut();
        waitFor(() -> closes.get() == 1);
    }

    @Test
    @DisplayName("A server that is not there ends the link, also when the listener comes late")
    void testNoServer() throws Exception {
        int port = server.port();
        server.close();
        WebSocketLink link = WebSocketLink.connect(URI.create("ws://localhost:" + port + "/ws/room"), null, TIMEOUT);
        Thread.sleep(500);
        link.listen(listener);
        waitFor(() -> closes.get() == 1);
        link.send("nowhere");
    }

    @Test
    @DisplayName("Closing sends the lines that were queued first, then ends the link once")
    void testCloseAfterQueue() throws Exception {
        WebSocketLink link = connect(null);
        link.listen(listener);
        for (int i = 0; i < 10; i++) {
            link.send("last " + i);
        }
        link.close();
        link.close();
        waitFor(() -> closes.get() == 1);
        waitFor(() -> server.received().size() == 10);
        assertEquals("last 9", server.received().get(9));
        assertEquals(1, closes.get());
    }
}
