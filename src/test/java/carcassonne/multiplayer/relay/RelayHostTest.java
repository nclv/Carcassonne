package carcassonne.multiplayer.relay;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import carcassonne.multiplayer.Link;
import carcassonne.multiplayer.LinkListener;
import carcassonne.testutils.MemoryLink;

/**
 * Tests how the single connection of the host to the relay is split into one link per guest.
 */
class RelayHostTest {
    private MemoryLink[] ends;
    private MemoryLink relay;
    private List<Recorder> guests;
    private RelayHost host;

    /** Records what one guest link receives. */
    private static final class Recorder implements LinkListener {
        final Link link;
        final List<String> lines = new ArrayList<>();
        int closes;

        Recorder(Link link) {
            this.link = link;
            link.listen(this);
        }

        @Override
        public void onLine(String line) {
            lines.add(line);
        }

        @Override
        public void onClose() {
            closes++;
        }
    }

    @BeforeEach
    void setUp() {
        ends = MemoryLink.pair();
        relay = ends[0];
        guests = new ArrayList<>();
        host = new RelayHost(ends[1], link -> guests.add(new Recorder(link)));
        host.start();
    }

    @Test
    @DisplayName("A guest that connects gets its own link, and lines travel in both directions with the id")
    void testGuestLink() {
        relay.send("+ 1");
        assertEquals(1, guests.size());
        relay.send("c 1 hello with spaces");
        assertEquals(List.of("hello with spaces"), guests.get(0).lines);
        guests.get(0).link.send("answer 1 2");
        assertEquals(List.of("c 1 answer 1 2"), ends[1].sent());
    }

    @Test
    @DisplayName("Guests are kept apart")
    void testTwoGuests() {
        relay.send("+ 1");
        relay.send("+ 2");
        relay.send("c 2 for two");
        relay.send("c 1 for one");
        assertEquals(List.of("for one"), guests.get(0).lines);
        assertEquals(List.of("for two"), guests.get(1).lines);
        guests.get(1).link.send("from two");
        assertEquals(List.of("c 2 from two"), ends[1].sent());
    }

    @Test
    @DisplayName("When the relay says a guest left, its link ends once and later lines for it are ignored")
    void testGuestLeaves() {
        relay.send("+ 3");
        relay.send("- 3");
        assertEquals(1, guests.get(0).closes);
        relay.send("c 3 late");
        guests.get(0).link.send("to nobody");
        guests.get(0).link.close();
        assertTrue(guests.get(0).lines.isEmpty());
        assertTrue(ends[1].sent().isEmpty());
        assertEquals(1, guests.get(0).closes);
        assertFalse(ends[1].isClosed());
    }

    @Test
    @DisplayName("Closing a guest link tells the relay and ends the link once")
    void testHostClosesGuest() {
        relay.send("+ 1");
        guests.get(0).link.close();
        guests.get(0).link.close();
        assertEquals(List.of("x 1"), ends[1].sent());
        assertEquals(1, guests.get(0).closes);
        relay.send("+ 1");
        assertEquals(2, guests.size());
    }

    @Test
    @DisplayName("A guest id can be used again after the guest has left")
    void testIdReuse() {
        relay.send("+ 1");
        relay.send("- 1");
        relay.send("+ 1");
        assertEquals(2, guests.size());
        relay.send("c 1 again");
        assertTrue(guests.get(0).lines.isEmpty());
        assertEquals(List.of("again"), guests.get(1).lines);
    }

    @Test
    @DisplayName("When the connection to the relay ends, every guest ends with it")
    void testRelayCloses() {
        relay.send("+ 1");
        relay.send("+ 2");
        relay.close();
        assertEquals(1, guests.get(0).closes);
        assertEquals(1, guests.get(1).closes);
    }

    @Test
    @DisplayName("Lines from the relay that do not follow the format end the connection")
    void testInvalidLines() {
        for (String line : new String[] {"", "hello", "+", "+ 0", "+ 5", "+ a", "+ 10", "+ 1 2", "c 1", "c 1 ", "x 1", "- 1 2", "C 1 x", "c  1 x"}) {
            setUp();
            relay.send(line);
            assertTrue(ends[1].isClosed(), "[" + line + "]");
        }
        setUp();
        relay.send("+ 1");
        relay.send("+ 1");
        assertTrue(ends[1].isClosed());
    }

    @Test
    @DisplayName("Lines for a guest that is unknown are ignored")
    void testUnknownGuest() {
        relay.send("c 2 who");
        relay.send("- 2");
        assertFalse(ends[1].isClosed());
    }
}
