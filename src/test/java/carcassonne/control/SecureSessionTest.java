package carcassonne.control;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.OptionalInt;
import java.util.concurrent.ScheduledThreadPoolExecutor;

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
import carcassonne.multiplayer.RoomId;
import carcassonne.multiplayer.SessionListener;
import carcassonne.multiplayer.crypto.NoiseException;
import carcassonne.multiplayer.relay.JoinCode;
import carcassonne.multiplayer.relay.SecureHost;
import carcassonne.multiplayer.relay.SecureLink;
import carcassonne.settings.GameSettings;
import carcassonne.testutils.MemoryLink;

/**
 * Tests a whole game between a host and a remote player when everything goes through the encrypted link.
 */
class SecureSessionTest {
    private static final int GRID = 9;
    private static final int ROTATIONS = 4;
    private static final Duration TIMEOUT = Duration.ofSeconds(5);
    private static final String ROOM = RoomId.create("test-access-key");
    private static final String RELAY = "localhost:8787";

    private final List<String> errors = Collections.synchronizedList(new ArrayList<>());
    private final List<String> hostEvents = Collections.synchronizedList(new ArrayList<>());
    private final ScheduledThreadPoolExecutor timer = new ScheduledThreadPoolExecutor(1, task -> {
        Thread thread = new Thread(task, "secure-session-test-timer");
        thread.setDaemon(true);
        return thread;
    });
    private RecordingUserInterface host;
    private SeatRoutingUserInterface router;
    private MainController controller;
    private ControllerFacade hostControl;
    private HostSession session;
    private SecureHost secureHost;

    @BeforeEach
    void setUp() {
        create(2);
    }

    private void create(int players) {
        GameSettings hostSettings = new GameSettings();
        hostSettings.setAIMoveDelay(0);
        hostSettings.setGridWidth(GRID);
        hostSettings.setGridHeight(GRID);
        hostSettings.setNumberOfPlayers(players);
        hostSettings.setTileStackSeed(5L);
        for (int seat = 0; seat < players; seat++) {
            hostSettings.setPlayerComputerControlled(false, seat);
        }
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
        session = new HostSession(game, router, hostSettings, timer, new Limits(8, TIMEOUT, 100_000, 100_000), System::nanoTime,
                new SessionListener() {
                    @Override
                    public void joined(int seat) {
                        hostEvents.add("joined " + seat);
                    }

                    @Override
                    public void left(int seat, String reason) {
                        hostEvents.add("left " + seat);
                    }
                });
        secureHost = new SecureHost(session, ROOM, timer, TIMEOUT, 4);
    }

    @AfterEach
    void tearDown() {
        secureHost.close();
        timer.shutdownNow();
    }

    /** A remote player with its own game state, connected through an encrypted link. */
    private final class Player {
        final RecordingUserInterface ui = new RecordingUserInterface();
        final MemoryLink[] ends = MemoryLink.pair();
        final List<String> notes = new ArrayList<>();
        final ClientSession client;

        Player(JoinCode code) throws NoiseException {
            secureHost.accept(ends[0]);
            SecureLink link = SecureLink.connect(ends[1], code, timer, TIMEOUT);
            client = new ClientSession(link, ui.userInterface, new GameSettings(), code.keyText(), new ClientSession.Listener() {
                @Override
                public void joined(int seat) {
                    notes.add("joined " + seat);
                }

                @Override
                public void closed(String reason) {
                    notes.add("closed");
                }
            });
            client.start();
        }

        boolean hasJoined() {
            return notes.contains("joined 1");
        }
    }

    @Test
    @DisplayName("A whole game runs through the encrypted link, and the carrier sees nothing but encrypted lines")
    void testJoinAndPlay() throws NoiseException {
        JoinCode code = secureHost.openSeat(1, RELAY);
        Player player = new Player(code);
        assertEquals(List.of("joined 1"), player.notes);
        assertEquals(List.of("joined 1"), hostEvents);
        assertTrue(router.isRemote(1));
        session.startGame();
        for (int turn = 0; turn < 10; turn++) {
            OptionalInt seat = controller.getActiveSeat();
            assertTrue(seat.isPresent());
            if (seat.getAsInt() == 0) {
                playTurn(hostControl, host);
            } else {
                playTurn(player.client.controls(), player.ui);
            }
            assertEquals(List.of(), errors, "No error after turn " + turn);
        }
        assertEquals(host.tilesShown, player.ui.tilesShown);
        assertFalse(player.notes.contains("closed"));

        List<String> carried = new ArrayList<>(player.ends[0].sent());
        carried.addAll(player.ends[1].sent());
        assertTrue(carried.size() > 40, "the game made " + carried.size() + " lines");
        for (String line : carried) {
            assertTrue(line.matches("^(n 1 1 |n |e )[A-Za-z0-9_-]+$"), line);
            assertFalse(line.contains(code.keyText()));
        }
    }

    @Test
    @DisplayName("A player with a wrong key gets no answer and never reaches the session")
    void testWrongKey() throws NoiseException {
        JoinCode right = secureHost.openSeat(1, RELAY);
        byte[] wrongKey = right.key();
        wrongKey[0] ^= 1;
        Player stranger = new Player(new JoinCode(RELAY, ROOM, 1, wrongKey));
        assertTrue(stranger.ends[0].sent().isEmpty());
        assertTrue(stranger.notes.contains("closed"));
        assertFalse(stranger.hasJoined());
        assertEquals(List.of(), hostEvents);
        assertFalse(session.isReady());
        assertFalse(router.isRemote(1));
    }

    @Test
    @DisplayName("The key of a seat works once, even though the encryption layer would accept it again")
    void testKeyIsSingleUse() throws NoiseException {
        JoinCode code = secureHost.openSeat(1, RELAY);
        Player first = new Player(code);
        assertTrue(first.hasJoined());
        first.client.leave();
        assertEquals(List.of("joined 1", "left 1"), hostEvents);
        Player second = new Player(code);
        assertFalse(second.hasJoined());
        assertTrue(second.notes.contains("closed"));
        assertFalse(router.isRemote(1));
    }

    @Test
    @DisplayName("A seat that was closed or never opened cannot be joined")
    void testClosedSeat() throws NoiseException {
        JoinCode code = secureHost.openSeat(1, RELAY);
        secureHost.closeSeat(1);
        Player player = new Player(code);
        assertTrue(player.ends[0].sent().isEmpty());
        assertFalse(player.hasJoined());
        Player other = new Player(new JoinCode(RELAY, ROOM, 3, new byte[32]));
        assertTrue(other.ends[0].sent().isEmpty());
        assertEquals(List.of(), hostEvents);
    }

    @Test
    @DisplayName("Only a few connections may wait in the handshake")
    void testPendingLimit() {
        SecureHost small = new SecureHost(session, ROOM, timer, TIMEOUT, 2);
        List<MemoryLink[]> waiting = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            MemoryLink[] pair = MemoryLink.pair();
            waiting.add(pair);
            small.accept(pair[0]);
        }
        MemoryLink[] extra = MemoryLink.pair();
        small.accept(extra[0]);
        assertTrue(extra[0].isClosed());
        assertTrue(waiting.stream().noneMatch(it -> it[0].isClosed()));
        waiting.get(0)[1].send("garbage");
        MemoryLink[] again = MemoryLink.pair();
        small.accept(again[0]);
        assertFalse(again[0].isClosed(), "a failed handshake frees its place");
    }

    @Test
    @DisplayName("Several remote players play together: each gets its own events, and only its own private ones")
    void testSeveralPlayers() throws NoiseException {
        secureHost.close();
        create(4);
        List<Player> players = new ArrayList<>();
        for (int seat = 1; seat <= 3; seat++) {
            players.add(new Player(secureHost.openSeat(seat, RELAY)));
        }
        for (int seat = 1; seat <= 3; seat++) {
            assertEquals(List.of("joined " + seat), players.get(seat - 1).notes);
        }
        assertEquals(List.of("joined 1", "joined 2", "joined 3"), hostEvents);
        session.startGame();
        List<Integer> turnsOfSeat = new ArrayList<>();
        for (int turn = 0; turn < 16; turn++) {
            int seat = controller.getActiveSeat().getAsInt();
            turnsOfSeat.add(seat);
            if (seat == 0) {
                playTurn(hostControl, host);
            } else {
                Player player = players.get(seat - 1);
                playTurn(player.client.controls(), player.ui);
            }
            assertEquals(List.of(), errors, "No error after turn " + turn);
        }
        assertTrue(turnsOfSeat.containsAll(List.of(0, 1, 2, 3)), "every seat had a turn: " + turnsOfSeat);
        for (int seat = 1; seat <= 3; seat++) {
            Player player = players.get(seat - 1);
            assertEquals(host.tilesShown, player.ui.tilesShown);
            assertFalse(player.ui.tileSelectionOwners.isEmpty());
            int own = seat;
            assertTrue(player.ui.tileSelectionOwners.stream().allMatch(it -> it == own),
                    "private events of seat " + seat + ": " + player.ui.tileSelectionOwners);
            assertFalse(player.notes.contains("closed"));
        }
    }

    @Test
    @DisplayName("A player with the key of another seat cannot take that seat")
    void testKeyOfAnotherSeat() throws NoiseException {
        secureHost.close();
        create(3);
        JoinCode first = secureHost.openSeat(1, RELAY);
        secureHost.openSeat(2, RELAY);
        Player impostor = new Player(new JoinCode(RELAY, ROOM, 2, first.key()));
        assertTrue(impostor.ends[0].sent().isEmpty());
        assertTrue(impostor.notes.contains("closed"));
        assertEquals(List.of(), hostEvents);
    }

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
