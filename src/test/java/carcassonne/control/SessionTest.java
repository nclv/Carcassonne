package carcassonne.control;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.OptionalInt;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BooleanSupplier;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import carcassonne.model.grid.GridDirection;
import carcassonne.model.terrain.RotationDirection;
import carcassonne.multiplayer.ClientSession;
import carcassonne.multiplayer.HostGame;
import carcassonne.multiplayer.HostSession;
import carcassonne.multiplayer.Limits;
import carcassonne.multiplayer.SessionListener;
import carcassonne.settings.GameSettings;
import carcassonne.testutils.MemoryLink;

/**
 * Tests the introduction, the limits and the play of a host session with clients that are connected in memory.
 */
class SessionTest {
    private static final int GRID = 9;
    private static final int ROTATIONS = 4;
    private static final Limits SMALL_LIMITS = new Limits(2, Duration.ofMillis(150), 30, 10);

    private final List<String> errors = Collections.synchronizedList(new ArrayList<>());
    private final List<String> hostEvents = Collections.synchronizedList(new ArrayList<>());
    private final AtomicLong clock = new AtomicLong();
    private final ScheduledThreadPoolExecutor timer = new ScheduledThreadPoolExecutor(1, task -> {
        Thread thread = new Thread(task, "session-test-timer");
        thread.setDaemon(true);
        return thread;
    });
    private GameSettings hostSettings;
    private RecordingUserInterface host;
    private SeatRoutingUserInterface router;
    private MainController controller;
    private ControllerFacade hostControl;
    private HostSession session;
    private HostGame hostGame;

    @BeforeEach
    void setUp() {
        hostSettings = new GameSettings();
        hostSettings.setAIMoveDelay(0);
        hostSettings.setGridWidth(GRID);
        hostSettings.setGridHeight(GRID);
        hostSettings.setNumberOfPlayers(2);
        hostSettings.setTileStackSeed(5L);
        hostSettings.setPlayerComputerControlled(false, 0);
        hostSettings.setPlayerComputerControlled(false, 1);
        host = new RecordingUserInterface();
        router = new SeatRoutingUserInterface(host.userInterface);
        controller = new MainController(hostSettings);
        controller.connect(router);
        ControllerAdapter adapter = new ControllerAdapter(controller, errors::add, Runnable::run);
        hostControl = adapter.forLocalSeats(router::isRemote);
        HostGame game = new HostGame() {
            @Override
            public ControllerFacade remoteSeat(int seat) {
                return adapter.forRemoteSeat(seat);
            }

            @Override
            public void startRound() {
                hostControl.requestNewRound();
            }
        };
        hostGame = game;
        session = createSession(SMALL_LIMITS);
    }

    private HostSession createSession(Limits limits) {
        return new HostSession(hostGame, router, hostSettings, timer, limits, clock::get, new SessionListener() {
            @Override
            public void joined(int seat) {
                hostEvents.add("joined " + seat);
            }

            @Override
            public void left(int seat, String reason) {
                hostEvents.add("left " + seat + ": " + reason);
            }
        });
    }

    @AfterEach
    void tearDown() {
        session.close();
        timer.shutdownNow();
    }

    /** A client with its own game state, connected to the host by an in-memory link. */
    private final class Client {
        final RecordingUserInterface ui = new RecordingUserInterface();
        final GameSettings settings = new GameSettings();
        final MemoryLink[] ends = MemoryLink.pair();
        final List<String> notes = new ArrayList<>();
        final ClientSession client;

        Client(String token) {
            client = new ClientSession(ends[1], ui.userInterface, settings, token, new ClientSession.Listener() {
                @Override
                public void joined(int seat) {
                    notes.add("joined " + seat);
                }

                @Override
                public void closed(String reason) {
                    notes.add("closed: " + reason);
                }
            });
        }

        Client connect() {
            session.accept(ends[0]);
            client.start();
            return this;
        }

        boolean hasJoined() {
            return notes.stream().anyMatch(it -> it.startsWith("joined"));
        }

        boolean isClosed() {
            return notes.stream().anyMatch(it -> it.startsWith("closed"));
        }
    }

    @Test
    @DisplayName("A client with the right token joins, and the whole game runs through the session")
    void testJoinAndPlay() {
        session = createSession(new Limits(8, Duration.ofSeconds(5), 100_000, 100_000)); // the test tries every spot, which a person would not
        Client client = new Client(session.openSeat(1)).connect();
        assertEquals(List.of("joined 1"), client.notes);
        assertEquals(List.of("joined 1"), hostEvents);
        assertTrue(router.isRemote(1));
        assertTrue(session.isReady());
        session.startGame();
        for (int turn = 0; turn < 10; turn++) {
            OptionalInt seat = controller.getActiveSeat();
            assertTrue(seat.isPresent());
            if (seat.getAsInt() == 0) {
                playTurn(hostControl, host);
            } else {
                playTurn(client.client.controls(), client.ui);
            }
            assertEquals(List.of(), errors, "No error after turn " + turn);
        }
        assertEquals(host.tilesShown, client.ui.tilesShown);
        assertTrue(client.ui.tileSelectionOwners.stream().allMatch(it -> it == 1));
        assertFalse(client.isClosed());
    }

    @Test
    @DisplayName("A wrong token is refused and the seat stays free")
    void testWrongToken() {
        session.openSeat(1);
        Client stranger = new Client("A".repeat(43)).connect();
        assertTrue(stranger.isClosed(), stranger.notes.toString());
        assertEquals(List.of("reject denied"), stranger.ends[0].sent());
        assertTrue(stranger.ends[0].isClosed());
        assertFalse(session.isReady());
        assertFalse(router.isRemote(1));
    }

    @Test
    @DisplayName("A different protocol version is refused with its own answer")
    void testWrongVersion() {
        String token = session.openSeat(1);
        MemoryLink[] ends = MemoryLink.pair();
        session.accept(ends[0]);
        ends[1].send("hello 99 " + token);
        assertEquals(List.of("reject version"), ends[0].sent());
        assertTrue(ends[0].isClosed());
        assertFalse(session.isReady());
    }

    @Test
    @DisplayName("A token works once: after the player left, nobody can use it again")
    void testTokenIsSingleUse() {
        String token = session.openSeat(1);
        Client first = new Client(token).connect();
        assertTrue(first.hasJoined());
        first.client.leave();
        assertEquals(List.of("joined 1", "left 1: The connection ended."), hostEvents);
        assertFalse(router.isRemote(1));
        Client second = new Client(token).connect();
        assertTrue(second.isClosed());
        assertFalse(second.hasJoined());
    }

    @Test
    @DisplayName("A second connection with the token of a seat that is taken is refused")
    void testSeatTaken() {
        String token = session.openSeat(1);
        Client first = new Client(token).connect();
        Client second = new Client(token).connect();
        assertTrue(second.isClosed());
        assertFalse(second.hasJoined());
        assertTrue(first.hasJoined());
        assertFalse(first.isClosed());
        assertTrue(router.isRemote(1));
    }

    @Test
    @DisplayName("A connection that does not introduce itself in time is closed and frees its place")
    void testHandshakeTimeout() throws InterruptedException {
        MemoryLink[] silent = MemoryLink.pair();
        session.accept(silent[0]);
        assertFalse(silent[0].isClosed());
        waitUntil(silent[0]::isClosed);
        assertTrue(silent[0].isClosed());
        MemoryLink[] next = MemoryLink.pair();
        session.accept(next[0]);
        assertFalse(next[0].isClosed(), "The place of the silent connection is free again");
    }

    @Test
    @DisplayName("Only a few connections may wait for their introduction")
    void testPendingLimit() {
        List<MemoryLink[]> waiting = new ArrayList<>();
        for (int i = 0; i < SMALL_LIMITS.maxPendingLinks(); i++) {
            MemoryLink[] pair = MemoryLink.pair();
            waiting.add(pair);
            session.accept(pair[0]);
        }
        MemoryLink[] extra = MemoryLink.pair();
        session.accept(extra[0]);
        assertTrue(extra[0].isClosed());
        assertTrue(waiting.stream().noneMatch(it -> it[0].isClosed()));
    }

    @Test
    @DisplayName("A connection that is not an introduction first is closed")
    void testNoIntroduction() {
        session.openSeat(1);
        MemoryLink[] ends = MemoryLink.pair();
        session.accept(ends[0]);
        ends[1].send("skip");
        assertTrue(ends[0].isClosed());
        assertFalse(session.isReady());
    }

    @Test
    @DisplayName("Too many lines close the connection and give the seat back to the host")
    void testRateLimit() {
        Client client = new Client(session.openSeat(1)).connect();
        assertTrue(router.isRemote(1));
        for (int line = 0; line < SMALL_LIMITS.burstLines() + 1; line++) {
            client.ends[1].send("skip");
        }
        assertTrue(client.ends[0].isClosed());
        assertTrue(client.isClosed());
        assertFalse(router.isRemote(1));
        assertTrue(hostEvents.stream().anyMatch(it -> it.startsWith("left 1: Too many lines")), hostEvents.toString());
    }

    @Test
    @DisplayName("The rate limit refills over time")
    void testRateLimitRefills() {
        Client client = new Client(session.openSeat(1)).connect();
        for (int line = 0; line < SMALL_LIMITS.burstLines() - 1; line++) { // the introduction used one place of the burst
            client.ends[1].send("skip");
        }
        assertFalse(client.ends[0].isClosed());
        clock.addAndGet(2_000_000_000L); // two seconds
        for (int line = 0; line < SMALL_LIMITS.linesPerSecond(); line++) {
            client.ends[1].send("skip");
        }
        assertFalse(client.ends[0].isClosed(), "Ten more lines are fine after two seconds");
    }

    @Test
    @DisplayName("A line that is not a request closes the connection")
    void testGarbageAfterWelcome() {
        Client client = new Client(session.openSeat(1)).connect();
        client.ends[1].send("placeTile 99999 1");
        assertTrue(client.ends[0].isClosed());
        assertFalse(router.isRemote(1));
        assertTrue(hostEvents.stream().anyMatch(it -> it.startsWith("left 1: Protocol error")), hostEvents.toString());
    }

    @Test
    @DisplayName("The client closes when the host sends something that is not valid")
    void testClientDistrustsHost() {
        Client client = new Client(session.openSeat(1)).connect();
        client.ends[0].send("bogus 1 2 3");
        assertTrue(client.isClosed(), client.notes.toString());
        assertTrue(client.notes.get(1).startsWith("closed: Protocol error"), client.notes.toString());
    }

    @Test
    @DisplayName("The game starts only when every open seat has its player")
    void testStartNeedsPlayers() {
        String token = session.openSeat(1);
        assertFalse(session.isReady());
        assertThrows(IllegalStateException.class, session::startGame);
        new Client(token).connect();
        assertTrue(session.isReady());
        session.startGame();
        assertThrows(IllegalStateException.class, () -> session.openSeat(0), "Nobody can join after the start");
    }

    @Test
    @DisplayName("Seats of the computer and seats that are open already cannot be opened")
    void testOpenSeatRules() {
        hostSettings.setPlayerComputerControlled(true, 0);
        assertThrows(IllegalStateException.class, () -> session.openSeat(0));
        session.openSeat(1);
        assertThrows(IllegalStateException.class, () -> session.openSeat(1));
        assertThrows(IllegalArgumentException.class, () -> session.openSeat(7));
        assertThrows(IllegalArgumentException.class, () -> session.openSeat(-1));
    }

    @Test
    @DisplayName("Tokens are long, random and different")
    void testTokens() {
        hostSettings.setPlayerComputerControlled(false, 2);
        String first = session.openSeat(1);
        String second = session.openSeat(2);
        assertNotEquals(first, second);
        assertEquals(43, first.length());
        assertTrue(first.matches("[A-Za-z0-9_-]+"));
    }

    private static void waitUntil(BooleanSupplier condition) throws InterruptedException {
        long end = System.nanoTime() + Duration.ofSeconds(5).toNanos();
        while (!condition.getAsBoolean() && System.nanoTime() < end) {
            Thread.sleep(10);
        }
    }

    // places a tile on any free spot that works, then puts a meeple on the first possible position or skips
    private void playTurn(ControllerFacade control, RecordingUserInterface ui) {
        int seat = controller.getActiveSeat().getAsInt();
        assertTrue(placeAnyTile(control, ui), "No tile of seat " + seat + " could be placed");
        for (GridDirection direction : GridDirection.values()) {
            if (controller.getActiveSeat().orElse(-1) != seat) {
                return;
            }
            control.requestMeeplePlacement(direction);
        }
        if (controller.getActiveSeat().orElse(-1) == seat) {
            control.requestSkip();
        }
    }

    private boolean placeAnyTile(ControllerFacade control, RecordingUserInterface ui) {
        int tilesBefore = host.tilesShown;
        for (List<Integer> spot : new ArrayList<>(ui.freeSpots)) {
            for (int rotation = 0; rotation < ROTATIONS; rotation++) {
                control.requestTilePlacement(spot.get(0), spot.get(1));
                if (host.tilesShown > tilesBefore) {
                    return true;
                }
                control.requestTileRotation(RotationDirection.RIGHT);
            }
        }
        return false;
    }
}
