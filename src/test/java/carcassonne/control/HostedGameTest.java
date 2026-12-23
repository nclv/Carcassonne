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
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import carcassonne.model.terrain.RotationDirection;
import carcassonne.multiplayer.RoomId;
import carcassonne.multiplayer.crypto.NoiseException;
import carcassonne.multiplayer.relay.HostedGame;
import carcassonne.multiplayer.relay.JoinCode;
import carcassonne.multiplayer.relay.JoinedGame;
import carcassonne.multiplayer.relay.Visit;
import carcassonne.settings.GameSettings;
import carcassonne.testutils.MemoryLink;
import carcassonne.testutils.RelayEmulator;

/**
 * Tests the host and the player of a game through the relay, with the real game controller of the host and an emulated
 * relay.
 */
class HostedGameTest {
    private static final String ROOM = RoomId.create("test-access-key");
    private static final String RELAY = "localhost:8787";
    private static final Duration WAIT = Duration.ofSeconds(10);

    private final List<String> hostEvents = Collections.synchronizedList(new ArrayList<>());
    private volatile Consumer<Visit> visitHandler = Visit::reject;
    private final ScheduledThreadPoolExecutor timer = new ScheduledThreadPoolExecutor(2, task -> {
        Thread thread = new Thread(task, "hosted-game-test-timer");
        thread.setDaemon(true);
        return thread;
    });
    private RecordingUserInterface host;
    private SeatRoutingUserInterface router;
    private MainController controller;
    private RelayEmulator relay;
    private HostedGame game;

    @BeforeEach
    void setUp() {
        GameSettings settings = new GameSettings();
        settings.setAIMoveDelay(0);
        settings.setGridWidth(9);
        settings.setGridHeight(9);
        settings.setNumberOfPlayers(2);
        settings.setTileStackSeed(5L);
        settings.setPlayerComputerControlled(false, 0);
        settings.setPlayerComputerControlled(false, 1);
        host = new RecordingUserInterface();
        router = new SeatRoutingUserInterface(host.userInterface);
        controller = new MainController(settings);
        controller.connect(router);
        MemoryLink[] hostEnds = MemoryLink.pair();
        relay = new RelayEmulator(hostEnds[0]);
        game = new HostedGame(controller, router, hostEnds[1], () -> true, RELAY, ROOM, timer, new HostedGame.Listener() {
            @Override
            public void seatJoined(int seat) {
                hostEvents.add("joined " + seat);
            }

            @Override
            public void seatLeft(int seat, String reason) {
                hostEvents.add("left " + seat);
            }

            @Override
            public void relayLost() {
                hostEvents.add("relay lost");
            }

            @Override
            public void chat(int sender, String text) {
                hostEvents.add("chat " + sender + " " + text);
            }

            @Override
            public void visitRequested(Visit visit) {
                visitHandler.accept(visit);
            }
        });
        game.start();
    }

    @AfterEach
    void tearDown() {
        game.close();
        timer.shutdownNow();
    }

    /** A remote player with its own game state. */
    private final class Player {
        final RecordingUserInterface ui = new RecordingUserInterface();
        final GameSettings settings = new GameSettings();
        final List<String> notes = Collections.synchronizedList(new ArrayList<>());
        final JoinedGame joined;

        Player(JoinCode code) throws NoiseException {
            joined = JoinedGame.join(relay.guest(), code, ui.userInterface, settings, listener());
        }

        // joins with an invitation code, as a visitor that the host has to let in
        Player(String invitation, String name) throws NoiseException {
            joined = JoinedGame.join(relay.guest(), ROOM, invitation, name, ui.userInterface, settings, listener());
        }

        private JoinedGame.Listener listener() {
            return new JoinedGame.Listener() {
                @Override
                public void joined(int seat) {
                    notes.add("joined " + seat);
                }

                @Override
                public void closed(String reason) {
                    notes.add("closed");
                }

                @Override
                public void chat(int sender, String text) {
                    notes.add("chat " + sender + " " + text);
                }

                @Override
                public void verification(String words) {
                    notes.add("words " + words);
                }
            };
        }
    }

    private static boolean waitUntil(BooleanSupplier condition) throws InterruptedException {
        long end = System.nanoTime() + WAIT.toNanos();
        while (!condition.getAsBoolean() && System.nanoTime() < end) {
            Thread.sleep(10);
        }
        return condition.getAsBoolean();
    }

    @Test
    @DisplayName("A player joins with the join code, and the game starts for both when every seat has its player")
    void testJoinAndStart() throws Exception {
        JoinCode code = game.openSeat(1);
        assertFalse(game.isReady());
        Player player = new Player(code);
        assertTrue(waitUntil(() -> player.notes.contains("joined 1")), player.notes.toString());
        assertEquals(List.of("joined 1"), hostEvents);
        assertTrue(game.isReady());
        assertTrue(router.isRemote(1));
        game.startGame();
        assertTrue(waitUntil(() -> host.tilesShown > 0 && player.ui.tilesShown == host.tilesShown), "the start tile did not reach the player");
        assertThrows(IllegalStateException.class, () -> game.openSeat(0), "nobody can join after the start");
    }

    @Test
    @DisplayName("The game cannot start while an open seat has no player")
    void testStartNeedsPlayers() {
        game.openSeat(1);
        assertFalse(game.isReady());
        assertThrows(IllegalStateException.class, game::startGame);
    }

    @Test
    @DisplayName("When a player leaves during the game, the host is told and plays the seat from then on")
    void testPlayerLeaves() throws Exception {
        Player player = new Player(game.openSeat(1));
        assertTrue(waitUntil(() -> player.notes.contains("joined 1")));
        game.startGame();
        assertTrue(waitUntil(() -> host.tilesShown > 0));
        player.joined.leave();
        assertTrue(waitUntil(() -> hostEvents.contains("left 1")), hostEvents.toString());
        assertFalse(router.isRemote(1));
        assertTrue(player.notes.contains("closed"));
    }

    @Test
    @DisplayName("Ending the game with the remote players closes their connections after a pause")
    void testCloseLater() throws Exception {
        Player player = new Player(game.openSeat(1));
        assertTrue(waitUntil(() -> player.notes.contains("joined 1")));
        game.closeLater(Duration.ofMillis(100));
        assertFalse(player.notes.contains("closed"), "the pause lets the last events through first");
        assertTrue(waitUntil(() -> player.notes.contains("closed")));
        assertTrue(waitUntil(() -> hostEvents.contains("left 1")));
    }

    @Test
    @DisplayName("When the relay is lost, the host is told and the players are gone")
    void testRelayLost() throws Exception {
        Player player = new Player(game.openSeat(1));
        assertTrue(waitUntil(() -> player.notes.contains("joined 1")));
        relay.dropHost();
        assertTrue(waitUntil(() -> hostEvents.contains("relay lost")), hostEvents.toString());
        assertTrue(waitUntil(() -> player.notes.contains("closed")));
        assertFalse(router.isRemote(1));
    }

    @Test
    @DisplayName("A join code with a wrong key is refused and the host never hears of it")
    void testWrongKey() throws Exception {
        JoinCode right = game.openSeat(1);
        byte[] wrongKey = right.key();
        wrongKey[0] ^= 1;
        Player stranger = new Player(new JoinCode(RELAY, ROOM, 1, wrongKey));
        assertTrue(waitUntil(() -> stranger.notes.contains("closed")), stranger.notes.toString());
        assertFalse(stranger.notes.contains("joined 1"));
        assertEquals(List.of(), hostEvents);
        assertFalse(game.isReady());
    }

    @Test
    @DisplayName("A message of a player reaches the host and the player with the seat the host knows, cleaned of everything unsafe")
    void testPlayerChat() throws Exception {
        Player player = new Player(game.openSeat(1));
        assertTrue(waitUntil(() -> player.notes.contains("joined 1")));
        player.joined.say("  hi \u202e  there\u0007 ");
        assertTrue(waitUntil(() -> hostEvents.contains("chat 1 hi there")), hostEvents.toString());
        assertTrue(waitUntil(() -> player.notes.contains("chat 1 hi there")), player.notes.toString());
        player.joined.say(" \u200b\n ");
        game.say("welcome");
        assertTrue(waitUntil(() -> player.notes.contains("chat -2 welcome")), player.notes.toString());
        assertEquals(1, hostEvents.stream().filter(event -> event.startsWith("chat 1")).count(), "empty messages are dropped");
    }

    @Test
    @DisplayName("A chat line carries the name of its sender, so a player knows the names before the game has started")
    void testChatTellsTheNames() throws Exception {
        controller.getSettings().setPlayerName("Hosty", 0);
        controller.getSettings().setPlayerName("Guesty", 1);
        Player player = new Player(game.openSeat(1));
        assertTrue(waitUntil(() -> player.notes.contains("joined 1")));
        assertNotEquals("Guesty", player.settings.getPlayerName(1), "nothing has told the names yet");
        player.joined.say("hello");
        assertTrue(waitUntil(() -> player.notes.contains("chat 1 hello")), player.notes.toString());
        assertEquals("Guesty", player.settings.getPlayerName(1));
        game.say("welcome");
        assertTrue(waitUntil(() -> player.notes.contains("chat -2 welcome")), player.notes.toString());
        assertEquals("Hosty", player.settings.getPlayerName(0));
    }

    @Test
    @DisplayName("When the player whose turn it is leaves, the computer plays the seat and the game goes on without interruption")
    void testComputerTakesOver() throws Exception {
        controller.getSettings().setPlayerComputerControlled(true, 0);
        Player player = new Player(game.openSeat(1));
        assertTrue(waitUntil(() -> player.notes.contains("joined 1")));
        game.startGame();
        assertTrue(waitUntil(() -> controller.getActiveSeat().orElse(-1) == 1), "the computer of seat 0 has to play first");
        int tilesBefore = host.tilesShown;
        player.joined.leave();
        assertTrue(waitUntil(() -> hostEvents.contains("left 1")), hostEvents.toString());
        assertTrue(waitUntil(() -> host.tilesShown > tilesBefore + 4), "the game did not go on after the player left");
        assertTrue(hostEvents.stream().anyMatch(event -> event.startsWith("chat -1 ")), "everybody is told: " + hostEvents);
    }

    @Test
    @DisplayName("A player who left comes back with the same join code, sees the game as it is, and plays again from the next turn")
    void testPlayerReturns() throws Exception {
        JoinCode code = game.openSeat(1);
        Player first = new Player(code);
        assertTrue(waitUntil(() -> first.notes.contains("joined 1")));
        game.startGame();
        assertTrue(waitUntil(() -> host.tilesShown > 0));
        first.joined.leave();
        assertTrue(waitUntil(() -> hostEvents.contains("left 1")), hostEvents.toString());
        assertFalse(router.isRemote(1));
        Player second = new Player(code);
        assertTrue(waitUntil(() -> second.notes.contains("joined 1")), second.notes.toString());
        assertTrue(waitUntil(() -> router.isRemote(1)));
        assertTrue(waitUntil(() -> second.ui.tilesShown == host.tilesShown), "the returning player did not see the board");
        assertTrue(waitUntil(
                () -> second.ui.count("setActivePlayer") > 0 && second.ui.count("updateScore") >= 2 && second.ui.count("updateStackSize") > 0));
        assertTrue(waitUntil(() -> second.notes.stream().anyMatch(note -> note.startsWith("chat -1 "))), second.notes.toString());
        assertEquals(List.of(), second.ui.tileSelectionOwners, "it is the turn of the host, and the computer still plays seat 1");
        playHostTurn(1);
        assertTrue(waitUntil(() -> second.ui.tileSelectionOwners.contains(1)), "the seat was not handed back at the next turn");
        assertFalse(second.notes.contains("closed"), second.notes.toString());
    }

    @Test
    @DisplayName("A player who comes back after several turns gets every tile and meeple, and the game does not end for them")
    void testReturnAfterSeveralTurns() throws Exception {
        JoinCode code = game.openSeat(1);
        Player first = new Player(code);
        assertTrue(waitUntil(() -> first.notes.contains("joined 1")));
        game.startGame();
        assertTrue(waitUntil(() -> host.tilesShown > 0));
        first.joined.leave();
        assertTrue(waitUntil(() -> hostEvents.contains("left 1")), hostEvents.toString());
        for (int turn = 0; turn < 4; turn++) {
            playHostTurn(2); // the computer plays seat 1 in between
            assertTrue(waitUntil(() -> controller.getActiveSeat().orElse(-1) == 0), "the turn did not come back to the host");
        }
        Player second = new Player(code);
        assertTrue(waitUntil(() -> second.notes.contains("joined 1")), second.notes.toString());
        assertTrue(waitUntil(() -> second.ui.tilesShown == host.tilesShown), "tiles: " + second.ui.tilesShown + " of " + host.tilesShown);
        assertTrue(host.tilesShown >= 5, "the game should have several tiles by now: " + host.tilesShown);
        assertTrue(waitUntil(() -> second.ui.count("updateScore") >= 2 && second.ui.count("setActivePlayer") > 0));
        assertFalse(second.notes.contains("closed"), "the returning player was disconnected: " + second.notes);
        playHostTurn(1);
        assertTrue(waitUntil(() -> second.ui.tileSelectionOwners.contains(1)));
        assertFalse(second.notes.contains("closed"), second.notes.toString());
    }

    @Test
    @DisplayName("A player who connects again replaces the old connection of the seat, which may be dead without the host knowing")
    void testConnectionReplaced() throws Exception {
        JoinCode code = game.openSeat(1);
        Player old = new Player(code);
        assertTrue(waitUntil(() -> old.notes.contains("joined 1")));
        game.startGame();
        assertTrue(waitUntil(() -> host.tilesShown > 0));
        Player replacement = new Player(code);
        assertTrue(waitUntil(() -> replacement.notes.contains("joined 1")), replacement.notes.toString());
        assertTrue(waitUntil(() -> old.notes.contains("closed")));
        assertTrue(waitUntil(() -> router.isRemote(1)));
        assertTrue(waitUntil(() -> replacement.ui.tilesShown == host.tilesShown));
        assertFalse(replacement.notes.contains("closed"));
    }

    @Test
    @DisplayName("A join code that was never valid, or whose seat was closed by the host, cannot be used after the start")
    void testNoReturnWithoutSeat() throws Exception {
        JoinCode code = game.openSeat(1);
        Player first = new Player(code);
        assertTrue(waitUntil(() -> first.notes.contains("joined 1")));
        game.startGame();
        game.closeSeat(1);
        assertTrue(waitUntil(() -> first.notes.contains("closed")));
        Player again = new Player(code);
        assertTrue(waitUntil(() -> again.notes.contains("closed")), again.notes.toString());
        assertFalse(again.notes.contains("joined 1"));
        assertFalse(router.isRemote(1));
    }

    @Test
    @DisplayName("A player with an invitation code is let in when the host approves, and both saw the same three words")
    void testInvitationApproved() throws Exception {
        HostedGame.Invitation invitation = game.invite(1);
        List<String> hostWords = Collections.synchronizedList(new ArrayList<>());
        List<String> hostNames = Collections.synchronizedList(new ArrayList<>());
        visitHandler = visit -> {
            hostWords.add(visit.words());
            hostNames.add(visit.name() + "/" + visit.seat());
            visit.approve();
        };
        Player player = new Player(invitation.code(), "  Zed  ");
        assertTrue(waitUntil(() -> player.notes.contains("joined 1")), player.notes.toString());
        assertEquals(1, hostWords.size());
        assertTrue(player.notes.contains("words " + hostWords.getFirst()), "host: " + hostWords + " player: " + player.notes);
        assertEquals(List.of("Zed/1"), hostNames);
        assertTrue(router.isRemote(1));
        assertEquals(List.of("joined 1"), hostEvents);
        game.startGame();
        assertTrue(waitUntil(() -> host.tilesShown > 0 && player.ui.tilesShown == host.tilesShown));
    }

    @Test
    @DisplayName("A player with an invitation code is turned away when the host does not approve, and never gets the seat")
    void testInvitationRefused() throws Exception {
        HostedGame.Invitation invitation = game.invite(1);
        Player refused = new Player(invitation.code(), "Zed");
        assertTrue(waitUntil(() -> refused.notes.contains("closed")), refused.notes.toString());
        assertFalse(refused.notes.contains("joined 1"));
        assertFalse(router.isRemote(1));
        assertEquals(List.of(), hostEvents);
        assertFalse(game.isReady());
    }

    @Test
    @DisplayName("A code that no seat has gets no question to the host")
    void testInvitationUnknown() throws Exception {
        game.invite(1);
        List<String> asked = Collections.synchronizedList(new ArrayList<>());
        visitHandler = visit -> {
            asked.add(visit.words());
            visit.approve();
        };
        Player stranger = new Player("amber-fox-river", "Zed");
        assertTrue(waitUntil(() -> stranger.notes.contains("closed")), stranger.notes.toString());
        assertEquals(List.of(), asked);
        assertFalse(router.isRemote(1));
    }

    @Test
    @DisplayName("A player who left a running game comes back with the invitation code, and the host decides again")
    void testInvitationReturn() throws Exception {
        HostedGame.Invitation invitation = game.invite(1);
        visitHandler = Visit::approve;
        Player first = new Player(invitation.code(), "Zed");
        assertTrue(waitUntil(() -> first.notes.contains("joined 1")), first.notes.toString());
        game.startGame();
        assertTrue(waitUntil(() -> host.tilesShown > 0));
        first.joined.leave();
        assertTrue(waitUntil(() -> hostEvents.contains("left 1")), hostEvents.toString());
        visitHandler = Visit::reject;
        Player refused = new Player(invitation.code(), "Zed");
        assertTrue(waitUntil(() -> refused.notes.contains("closed")), refused.notes.toString());
        assertFalse(router.isRemote(1));
        visitHandler = Visit::approve;
        Player second = new Player(invitation.code(), "Zed");
        assertTrue(waitUntil(() -> second.notes.contains("joined 1")), second.notes.toString());
        assertTrue(waitUntil(() -> router.isRemote(1)));
        assertTrue(waitUntil(() -> second.ui.tilesShown == host.tilesShown), "the returning player did not see the board");
    }

    @Test
    @DisplayName("A request that waits for the host does not hold the seat: the long code still works meanwhile")
    void testLongCodeBesideInvitation() throws Exception {
        HostedGame.Invitation invitation = game.invite(1);
        List<Visit> waiting = Collections.synchronizedList(new ArrayList<>());
        visitHandler = waiting::add;
        Player visitor = new Player(invitation.code(), "Zed");
        assertTrue(waitUntil(() -> !waiting.isEmpty()));
        Player secure = new Player(invitation.secureCode());
        assertTrue(waitUntil(() -> secure.notes.contains("joined 1")), secure.notes.toString());
        waiting.getFirst().approve();
        assertTrue(waitUntil(() -> visitor.notes.contains("closed")), "the seat has its player, so the visitor cannot take it: " + visitor.notes);
        assertFalse(visitor.notes.contains("joined 1"));
        assertTrue(router.isRemote(1));
        assertFalse(secure.notes.contains("closed"));
    }

    // places a tile of the host on any spot that works and skips the meeple, then waits for the given number of changes of
    // the active player
    private void playHostTurn(int turnChanges) throws Exception {
        ControllerFacade control = controller.getLocalSeatsFacade(router::isRemote);
        int tilesBefore = host.tilesShown;
        long changesBefore = host.count("setActivePlayer");
        boolean placed = false;
        List<List<Integer>> spots = new ArrayList<>(host.freeSpots);
        Collections.reverse(spots); // the newest highlights are free, the old ones may be taken by now
        for (List<Integer> spot : spots) {
            for (int rotation = 0; rotation < 4 && !placed; rotation++) {
                control.requestTilePlacement(spot.get(0), spot.get(1));
                placed = waitFor(() -> host.tilesShown > tilesBefore, 300);
                if (!placed) {
                    control.requestTileRotation(RotationDirection.RIGHT);
                }
            }
            if (placed) {
                break;
            }
        }
        assertTrue(placed, "no tile of the host could be placed");
        control.requestSkip();
        assertTrue(waitUntil(() -> host.count("setActivePlayer") >= changesBefore + turnChanges), "the turn of the host did not end");
    }

    private static boolean waitFor(BooleanSupplier condition, long milliseconds) throws InterruptedException {
        long end = System.nanoTime() + Duration.ofMillis(milliseconds).toNanos();
        while (!condition.getAsBoolean() && System.nanoTime() < end) {
            Thread.sleep(10);
        }
        return condition.getAsBoolean();
    }

    @Test
    @DisplayName("A relay address that is not valid is refused before anything is started")
    void testInvalidRelay() {
        assertThrows(IllegalArgumentException.class, () -> HostedGame.open(controller, router, "not a host name", "some key", null));
    }
}
