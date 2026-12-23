package carcassonne.control;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.function.BooleanSupplier;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import carcassonne.model.grid.GridDirection;
import carcassonne.model.terrain.RotationDirection;
import carcassonne.multiplayer.ClientSession;
import carcassonne.multiplayer.HostGame;
import carcassonne.multiplayer.HostSession;
import carcassonne.multiplayer.Limits;
import carcassonne.multiplayer.LinkListener;
import carcassonne.multiplayer.SessionListener;
import carcassonne.multiplayer.crypto.NoiseException;
import carcassonne.multiplayer.relay.InviteCode;
import carcassonne.multiplayer.relay.JoinCode;
import carcassonne.multiplayer.relay.JoinedGame;
import carcassonne.multiplayer.relay.RelayApi;
import carcassonne.multiplayer.relay.RelayHost;
import carcassonne.multiplayer.relay.SecureHost;
import carcassonne.multiplayer.relay.SecureLink;
import carcassonne.multiplayer.relay.WebSocketLink;
import carcassonne.settings.GameSettings;

/**
 * Plays against a running relay, which is the Worker of the relay folder started with {@code wrangler dev} or deployed.
 * It only runs when {@code CARCASSONNE_RELAY_HOST} (for example localhost:8787) is set, see docs of the relay. If the
 * relay asks for an access key, set {@code CARCASSONNE_RELAY_KEY} too. Nothing is written to the relay except rooms
 * that live as long as the test, and a few invitation codes that expire.
 */
@EnabledIfEnvironmentVariable(named = "CARCASSONNE_RELAY_HOST", matches = ".+")
class RelayEndToEndTest {
    private static final String RELAY = System.getenv("CARCASSONNE_RELAY_HOST");
    private static final String ACCESS_KEY = System.getenv("CARCASSONNE_RELAY_KEY"); // null for a relay that does not ask
    private static final int GRID = 9;
    private static final Duration TIMEOUT = Duration.ofSeconds(10);

    private final List<String> errors = Collections.synchronizedList(new ArrayList<>());
    private final List<String> hostEvents = Collections.synchronizedList(new ArrayList<>());
    private final ScheduledThreadPoolExecutor timer = new ScheduledThreadPoolExecutor(2, task -> {
        Thread thread = new Thread(task, "relay-test-timer");
        thread.setDaemon(true);
        return thread;
    });
    private RecordingUserInterface host;
    private SeatRoutingUserInterface router;
    private MainController controller;
    private ControllerFacade hostControl;
    private HostSession session;
    private SecureHost secureHost;
    private String room;
    private RelayApi.Room created;
    private WebSocketLink hostSocket;

    @BeforeEach
    void setUp() throws Exception {
        GameSettings hostSettings = new GameSettings();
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
        session = new HostSession(game, router, hostSettings, timer, Limits.DEFAULT, System::nanoTime, new SessionListener() {
            @Override
            public void joined(int seat) {
                hostEvents.add("joined " + seat);
            }

            @Override
            public void left(int seat, String reason) {
                hostEvents.add("left " + seat);
            }
        });
        created = RelayApi.createRoom(RELAY, ACCESS_KEY);
        room = created.roomId();
        secureHost = new SecureHost(session, room, timer, TIMEOUT, 4);
    }

    @AfterEach
    void tearDown() {
        if (hostSocket != null) {
            hostSocket.close();
        }
        secureHost.close();
        timer.shutdownNow();
    }

    private static URI uri(String roomId) {
        boolean local = RELAY.startsWith("localhost");
        return URI.create((local ? "ws://" : "wss://") + RELAY + "/ws/" + roomId);
    }

    private void startHost() throws InterruptedException {
        hostSocket = WebSocketLink.connect(uri(room), created.hostToken(), TIMEOUT);
        new RelayHost(hostSocket, secureHost::accept).start();
        assertTrue(waitUntil(hostSocket::isOpen, TIMEOUT), "the relay did not accept the host");
    }

    private static boolean waitUntil(BooleanSupplier condition, Duration limit) throws InterruptedException {
        long end = System.nanoTime() + limit.toNanos();
        while (!condition.getAsBoolean() && System.nanoTime() < end) {
            Thread.sleep(10);
        }
        return condition.getAsBoolean();
    }

    /** Tells whether a connection that wants into a room is turned away: the link ends without ever being open. */
    private static boolean isRefused(WebSocketLink link) throws InterruptedException {
        boolean[] closed = new boolean[1];
        link.listen(new LinkListener() {
            @Override
            public void onLine(String line) {
                // a refused connection receives nothing
            }

            @Override
            public void onClose() {
                closed[0] = true;
            }
        });
        return waitUntil(() -> closed[0], TIMEOUT);
    }

    private final class Player {
        final RecordingUserInterface ui = new RecordingUserInterface();
        final List<String> notes = Collections.synchronizedList(new ArrayList<>());
        final ClientSession client;

        Player(JoinCode code) throws NoiseException {
            SecureLink link = SecureLink.connect(WebSocketLink.connect(code.uri(), null, TIMEOUT), code, timer, TIMEOUT);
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
    }

    @Test
    @DisplayName("A host and a remote player play through the real relay, encrypted end to end")
    void testPlayThroughRelay() throws Exception {
        startHost();
        JoinCode code = secureHost.openSeat(1, RELAY);
        Player player = new Player(code);
        assertTrue(waitUntil(() -> player.notes.contains("joined 1"), TIMEOUT), "the player did not join: " + player.notes);
        assertEquals(List.of("joined 1"), hostEvents);
        session.startGame();
        assertTrue(waitUntil(() -> player.ui.tilesShown == host.tilesShown && host.tilesShown > 0, TIMEOUT));
        for (int turn = 0; turn < 4; turn++) {
            OptionalInt seat = controller.getActiveSeat();
            assertTrue(seat.isPresent());
            int shown = host.tilesShown;
            if (seat.getAsInt() == 0) {
                playLocalTurn();
            } else {
                assertTrue(playRemoteTurn(player), "the remote turn did not go through");
            }
            assertTrue(waitUntil(() -> player.ui.tilesShown == host.tilesShown && host.tilesShown > shown, TIMEOUT),
                    "turn " + turn + " did not reach the player");
            assertEquals(List.of(), errors);
        }
        assertFalse(player.notes.contains("closed"), player.notes.toString());
    }

    @Test
    @DisplayName("The relay turns away a room id that it did not make")
    void testUnknownRoom() throws Exception {
        char other = room.charAt(0) == 'A' ? 'B' : 'A';
        assertTrue(isRefused(WebSocketLink.connect(uri(other + room.substring(1)), null, TIMEOUT)));
        assertTrue(isRefused(WebSocketLink.connect(uri("A".repeat(64)), created.hostToken(), TIMEOUT)));
    }

    @Test
    @DisplayName("Nobody can host without the token of the room, and a guest cannot come before the host")
    void testHostNeedsToken() throws Exception {
        assertTrue(isRefused(WebSocketLink.connect(uri(room), "not the host token", TIMEOUT)), "wrong token");
        assertTrue(isRefused(WebSocketLink.connect(uri(room), null, TIMEOUT)), "guest without host");
        RelayApi.Room other = RelayApi.createRoom(RELAY, ACCESS_KEY);
        assertTrue(isRefused(WebSocketLink.connect(uri(room), other.hostToken(), TIMEOUT)), "the token of another room");
    }

    @Test
    @DisplayName("Only one host per room")
    void testOneHost() throws Exception {
        startHost();
        JoinCode code = secureHost.openSeat(1, RELAY);
        Player player = new Player(code);
        assertTrue(waitUntil(() -> player.notes.contains("joined 1"), TIMEOUT));
        assertTrue(isRefused(WebSocketLink.connect(uri(room), created.hostToken(), TIMEOUT)), "second host");
        assertFalse(player.notes.contains("closed"));
    }

    @Test
    @DisplayName("The relay finds the room of an invitation code, refuses a code that another room has, and knows nothing about other codes")
    void testInvitationCodes() throws Exception {
        String code = InviteCode.random(new SecureRandom());
        assertEquals(Optional.empty(), RelayApi.resolve(RELAY, code));
        RelayApi.registerCodes(RELAY, created, List.of(code));
        assertEquals(Optional.of(room), RelayApi.resolve(RELAY, code));
        RelayApi.registerCodes(RELAY, created, List.of(code)); // the same room may register it again
        RelayApi.Room other = RelayApi.createRoom(RELAY, ACCESS_KEY);
        RelayApi.RelayException taken = assertThrows(RelayApi.RelayException.class, () -> RelayApi.registerCodes(RELAY, other, List.of(code)));
        assertEquals(RelayApi.RelayException.Kind.TAKEN, taken.kind());
        RelayApi.Room forged = new RelayApi.Room(room, other.hostToken());
        assertThrows(RelayApi.RelayException.class, () -> RelayApi.registerCodes(RELAY, forged, List.of(InviteCode.random(new SecureRandom()))),
                "the token of another room");
        assertEquals(Optional.empty(), RelayApi.resolve(RELAY, InviteCode.random(new SecureRandom())));
    }

    @Test
    @DisplayName("A player joins with an invitation code through the real relay, after the host compared the three words")
    void testInvitationThroughRelay() throws Exception {
        startHost();
        secureHost.openSeat(1, RELAY);
        String invitation = InviteCode.random(new SecureRandom());
        RelayApi.registerCodes(RELAY, created, List.of(invitation));
        secureHost.addInvitation(1, invitation);
        List<String> hostWords = Collections.synchronizedList(new ArrayList<>());
        secureHost.setVisitListener(visit -> {
            hostWords.add(visit.words());
            visit.approve();
        });
        List<String> notes = Collections.synchronizedList(new ArrayList<>());
        RecordingUserInterface ui = new RecordingUserInterface();
        JoinedGame.join(RELAY, invitation, "Zed", ui.userInterface, new GameSettings(), new JoinedGame.Listener() {
            @Override
            public void joined(int seat) {
                notes.add("joined " + seat);
            }

            @Override
            public void closed(String reason) {
                notes.add("closed");
            }

            @Override
            public void verification(String words) {
                notes.add("words " + words);
            }
        });
        assertTrue(waitUntil(() -> notes.contains("joined 1"), TIMEOUT), notes.toString());
        assertEquals(1, hostWords.size());
        assertTrue(notes.contains("words " + hostWords.getFirst()));
        assertEquals(List.of("joined 1"), hostEvents);
    }

    @Test
    @DisplayName("A player with a wrong key is closed and the host never hears of it")
    void testWrongKey() throws Exception {
        startHost();
        JoinCode right = secureHost.openSeat(1, RELAY);
        byte[] wrongKey = right.key();
        wrongKey[0] ^= 1;
        Player stranger = new Player(new JoinCode(RELAY, room, 1, wrongKey));
        assertTrue(waitUntil(() -> stranger.notes.contains("closed"), TIMEOUT), stranger.notes.toString());
        assertEquals(List.of(), hostEvents);
    }

    private void playLocalTurn() {
        int seat = controller.getActiveSeat().getAsInt();
        int tilesBefore = host.tilesShown;
        boolean placed = false;
        for (List<Integer> spot : new ArrayList<>(host.freeSpots)) {
            for (int rotation = 0; rotation < 4 && !placed; rotation++) {
                hostControl.requestTilePlacement(spot.get(0), spot.get(1));
                placed = host.tilesShown > tilesBefore;
                if (!placed) {
                    hostControl.requestTileRotation(RotationDirection.RIGHT);
                }
            }
        }
        assertTrue(placed, "no tile of seat " + seat + " could be placed");
        for (GridDirection direction : GridDirection.values()) {
            if (controller.getActiveSeat().orElse(-1) != seat) {
                return;
            }
            hostControl.requestMeeplePlacement(direction);
        }
        if (controller.getActiveSeat().orElse(-1) == seat) {
            hostControl.requestSkip();
        }
    }

    // a person sends a few lines, so the turn is tried slowly: each attempt waits for the host to answer
    private boolean playRemoteTurn(Player player) throws InterruptedException {
        int tilesBefore = host.tilesShown;
        ControllerFacade control = player.client.controls();
        boolean placed = false;
        for (List<Integer> spot : new ArrayList<>(player.ui.freeSpots)) {
            for (int rotation = 0; rotation < 4 && !placed; rotation++) {
                control.requestTilePlacement(spot.get(0), spot.get(1));
                placed = waitUntil(() -> host.tilesShown > tilesBefore, Duration.ofMillis(500));
                if (!placed) {
                    control.requestTileRotation(RotationDirection.RIGHT);
                }
            }
        }
        if (placed) {
            control.requestSkip();
            return waitUntil(() -> controller.getActiveSeat().orElse(-1) != 1, TIMEOUT);
        }
        return false;
    }
}
