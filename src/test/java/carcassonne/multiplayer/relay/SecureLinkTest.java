package carcassonne.multiplayer.relay;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.function.BooleanSupplier;
import java.util.function.UnaryOperator;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import carcassonne.multiplayer.Limits;
import carcassonne.multiplayer.Link;
import carcassonne.multiplayer.LinkListener;
import carcassonne.multiplayer.RoomId;
import carcassonne.multiplayer.crypto.NoiseException;
import carcassonne.testutils.MemoryLink;

/**
 * Tests the encrypted link between a player and a host, with the attacks that someone who carries the lines can try.
 */
class SecureLinkTest {
    private static final String ROOM = RoomId.create("test-access-key");
    private static final byte[] KEY = new byte[32];
    private static final Duration TIMEOUT = Duration.ofMillis(200);

    static {
        Arrays.fill(KEY, (byte) 9);
    }

    private final ScheduledThreadPoolExecutor timer = new ScheduledThreadPoolExecutor(1, task -> {
        Thread thread = new Thread(task, "secure-link-test-timer");
        thread.setDaemon(true);
        return thread;
    });
    private MemoryLink[] ends;
    private final List<String> hostLines = Collections.synchronizedList(new ArrayList<>());
    private final List<String> playerLines = Collections.synchronizedList(new ArrayList<>());
    private final List<String> events = Collections.synchronizedList(new ArrayList<>());
    private SecureLink hostLink;
    private SecureLink playerLink;
    private volatile UnaryOperator<String> mutator = UnaryOperator.identity();

    /** A link that lets the test change or drop the lines that the player sends. */
    private final class Tap implements Link {
        private final Link inner;

        Tap(Link inner) {
            this.inner = inner;
        }

        @Override
        public void listen(LinkListener listener) {
            inner.listen(listener);
        }

        @Override
        public void send(String line) {
            String changed = mutator.apply(line);
            if (changed != null) {
                inner.send(changed);
            }
        }

        @Override
        public void close() {
            inner.close();
        }
    }

    private static LinkListener recorder(List<String> lines, List<String> events, String name) {
        return new LinkListener() {
            @Override
            public void onLine(String line) {
                lines.add(line);
            }

            @Override
            public void onClose() {
                events.add(name + " closed");
            }
        };
    }

    @BeforeEach
    void setUp() {
        ends = MemoryLink.pair();
    }

    @AfterEach
    void tearDown() {
        timer.shutdownNow();
    }

    private SecureLink.Acceptance acceptance() {
        return new SecureLink.Acceptance() {
            @Override
            public void established(SecureLink link) {
                events.add("established");
                hostLink = link;
                link.listen(recorder(hostLines, events, "host"));
            }

            @Override
            public void failed() {
                events.add("failed");
            }
        };
    }

    private void accept(Link carrier, String room, byte[] key) {
        SecureLink.accept(carrier, seat -> seat == 1 ? key.clone() : null, room, timer, TIMEOUT, acceptance());
    }

    private void connect(Link carrier, String room, int seat, byte[] key) throws NoiseException {
        playerLink = SecureLink.connect(carrier, new JoinCode("localhost:8787", room, seat, key), timer, TIMEOUT);
        playerLink.listen(recorder(playerLines, events, "player"));
    }

    private void establish() throws NoiseException {
        accept(ends[0], ROOM, KEY);
        connect(new Tap(ends[1]), ROOM, 1, KEY);
        assertTrue(events.contains("established"));
    }

    private static void waitFor(BooleanSupplier condition) throws InterruptedException {
        for (int i = 0; i < 100 && !condition.getAsBoolean(); i++) {
            Thread.sleep(20);
        }
        assertTrue(condition.getAsBoolean());
    }

    @Test
    @DisplayName("Lines travel in both directions once the handshake is done")
    void testBothDirections() throws NoiseException {
        establish();
        playerLink.send("hello 1 token");
        hostLink.send("welcome 1");
        hostLink.send("show tile Road");
        assertEquals(List.of("hello 1 token"), hostLines);
        assertEquals(List.of("welcome 1", "show tile Road"), playerLines);
    }

    @Test
    @DisplayName("Lines sent before the host has answered wait and are delivered in order")
    void testEarlyLines() throws NoiseException {
        connect(ends[1], ROOM, 1, KEY);
        playerLink.send("first");
        playerLink.send("second");
        accept(ends[0], ROOM, KEY);
        assertEquals(List.of("first", "second"), hostLines);
    }

    @Test
    @DisplayName("The carrier sees only handshake and encrypted lines, never the content, and equal lines look different")
    void testCarrierSeesNothing() throws NoiseException {
        establish();
        playerLink.send("hello 1 super-secret-token");
        playerLink.send("hello 1 super-secret-token");
        hostLink.send("welcome 1");
        List<String> all = new ArrayList<>(ends[0].sent());
        all.addAll(ends[1].sent());
        assertEquals(5, all.size());
        for (String line : all) {
            assertTrue(line.matches("^(n 1 1 |n |e )[A-Za-z0-9_-]+$"), line);
            assertFalse(line.contains("secret") || line.contains("welcome") || line.contains("hello"));
        }
        List<String> fromPlayer = ends[1].sent();
        assertNotEquals(fromPlayer.get(1), fromPlayer.get(2));
    }

    @Test
    @DisplayName("The longest line of the protocol goes through, a longer one ends the link, and text is kept exactly")
    void testLineSizes() throws NoiseException {
        establish();
        String longest = "x".repeat(Limits.MAX_LINE_LENGTH);
        String accents = "accents \u00e9\u00e8 \u65e5\u672c \ud83d\ude00";
        playerLink.send(longest);
        hostLink.send(accents);
        assertEquals(List.of(longest), hostLines);
        assertEquals(List.of(accents), playerLines);
        assertEquals(SecureLink.MAX_DATA_LINE, ends[1].sent().get(1).length());
        playerLink.send("x".repeat(Limits.MAX_LINE_LENGTH + 1));
        assertTrue(events.contains("host closed") && events.contains("player closed"));
    }

    @Test
    @DisplayName("A wrong key gets no answer at all and the connection is closed")
    void testWrongKey() throws NoiseException {
        byte[] other = KEY.clone();
        other[0] ^= 1;
        accept(ends[0], ROOM, KEY);
        connect(ends[1], ROOM, 1, other);
        assertTrue(ends[0].sent().isEmpty());
        assertTrue(ends[0].isClosed());
        assertEquals(List.of("failed", "player closed"), events);
    }

    @Test
    @DisplayName("A seat that is not open and a wrong room get no answer either, so a stranger learns nothing")
    void testWrongSeatAndRoom() throws NoiseException {
        accept(ends[0], ROOM, KEY);
        connect(ends[1], ROOM, 2, KEY);
        assertTrue(ends[0].sent().isEmpty() && ends[0].isClosed());
        assertEquals(List.of("failed", "player closed"), events);
        events.clear();
        MemoryLink[] second = MemoryLink.pair();
        accept(second[0], ROOM, KEY);
        connect(second[1], RoomId.create("other-key"), 1, KEY);
        assertTrue(second[0].sent().isEmpty() && second[0].isClosed());
        assertEquals(List.of("failed", "player closed"), events);
    }

    @Test
    @DisplayName("Garbage before the handshake closes the connection")
    void testGarbage() {
        String a64 = "A".repeat(64);
        String valid = "n 1 1 " + a64;
        for (String line : new String[] {"", "n", "e abc", "hello 1 token", "n 2 1 " + a64, "n 1 10 " + a64, "n 1 a " + a64, "n 1 1", "n 1 1 ",
                valid + " x", valid + "=", "n 1 1 " + "A".repeat(63), "n 1 1 " + "A".repeat(300), "N 1 1 " + a64, "n 1 1 +" + "A".repeat(63)}) {
            MemoryLink[] pair = MemoryLink.pair();
            events.clear();
            accept(pair[0], ROOM, KEY);
            pair[1].send(line);
            assertTrue(pair[0].isClosed(), "[" + line + "]");
            assertTrue(pair[0].sent().isEmpty());
            assertEquals(List.of("failed"), events, "[" + line + "]");
        }
    }

    @Test
    @DisplayName("A changed encrypted line ends the connection")
    void testTamperedLine() throws NoiseException {
        mutator = line -> line.startsWith("e ") ? line.substring(0, 5) + (line.charAt(5) == 'A' ? 'B' : 'A') + line.substring(6) : line;
        establish();
        playerLink.send("one");
        assertTrue(hostLines.isEmpty());
        assertTrue(events.contains("host closed"));
    }

    @Test
    @DisplayName("A repeated encrypted line ends the connection")
    void testRepeatedLine() throws NoiseException {
        establish();
        playerLink.send("one");
        ends[1].send(ends[1].sent().get(1));
        assertEquals(List.of("one"), hostLines);
        assertTrue(events.contains("host closed"));
    }

    @Test
    @DisplayName("A dropped encrypted line ends the connection at the next one")
    void testDroppedLine() throws NoiseException {
        establish();
        mutator = line -> null;
        playerLink.send("lost");
        mutator = UnaryOperator.identity();
        playerLink.send("after the lost one");
        assertTrue(hostLines.isEmpty());
        assertTrue(events.contains("host closed"));
    }

    @Test
    @DisplayName("A line of one direction sent back the other way does not decrypt")
    void testReflectedLine() throws NoiseException {
        establish();
        playerLink.send("to host");
        hostLink.send("to player");
        ends[1].send(ends[0].sent().get(1)); // what the host sent, handed to the host as if the player had sent it
        assertTrue(events.contains("host closed"));
        assertEquals(List.of("to host"), hostLines);
    }

    @Test
    @DisplayName("A replayed first message cannot be used to send anything valid")
    void testReplayedHello() throws NoiseException {
        establish();
        playerLink.send("hello 1 token");
        String hello = ends[1].sent().get(0);
        String data = ends[1].sent().get(1);
        events.clear();
        MemoryLink[] second = MemoryLink.pair();
        accept(second[0], ROOM, KEY);
        second[1].send(hello);
        assertTrue(events.contains("established"), "the host cannot tell a replay, but the replayer has no key");
        second[1].send(data);
        assertTrue(second[0].isClosed());
        assertTrue(events.contains("host closed"));
    }

    @Test
    @DisplayName("A connection that does not finish the handshake in time is closed")
    void testTimeout() throws Exception {
        accept(ends[0], ROOM, KEY);
        waitFor(() -> events.contains("failed"));
        assertTrue(ends[0].isClosed());
        setUp();
        events.clear();
        connect(ends[1], ROOM, 1, KEY);
        waitFor(() -> events.contains("player closed"));
        assertTrue(ends[1].isClosed());
    }

    @Test
    @DisplayName("Closing ends both links once, and nothing is sent afterwards")
    void testClose() throws NoiseException {
        establish();
        playerLink.close();
        playerLink.close();
        hostLink.close();
        playerLink.send("late");
        hostLink.send("late");
        assertEquals(1, Collections.frequency(events, "player closed"));
        assertEquals(1, Collections.frequency(events, "host closed"));
        assertTrue(hostLines.isEmpty() && playerLines.isEmpty());
        assertEquals(1, ends[1].sent().size());
    }
}
