package carcassonne.control;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import carcassonne.model.MeepleKind;
import carcassonne.model.grid.GridDirection;
import carcassonne.model.terrain.RotationDirection;
import carcassonne.model.tile.Expansion;
import carcassonne.multiplayer.EventDecoder;
import carcassonne.multiplayer.EventEncoder;
import carcassonne.multiplayer.RequestDecoder;
import carcassonne.multiplayer.RequestEncoder;
import carcassonne.settings.GameSettings;

/**
 * Plays a game between the host (seat 0) and a remote client (seat 1) over an in-memory link. Everything the two sides
 * tell each other goes through the real text lines of the protocol. The client keeps its own mirror of the game, which
 * must follow the host exactly: a difference in a meeple count or a tile placement makes the decoder report an error.
 */
class RemoteGameTest {
    private static final int GRID = 9;
    private static final int ROTATIONS = 4;
    private static final int TURNS = 14;

    private final List<String> errors = new ArrayList<>();
    private final List<String> eventLines = new ArrayList<>();
    private final List<String> requestLines = new ArrayList<>();
    private RecordingUserInterface host;
    private RecordingUserInterface client;
    private GameSettings clientSettings;
    private MainController controller;
    private ControllerFacade hostControl;
    private ControllerFacade clientControl;

    @BeforeEach
    void setUp() {
        GameSettings hostSettings = new GameSettings();
        hostSettings.setAIMoveDelay(0);
        hostSettings.setGridWidth(GRID);
        hostSettings.setGridHeight(GRID);
        hostSettings.setNumberOfPlayers(2);
        hostSettings.setTileStackSeed(5L);
        Expansion.TRADERS_AND_BUILDERS.addTo(hostSettings.getTileDistribution()); // the client learns about builders, pigs and goods
        hostSettings.setKingAndRobber(true);
        hostSettings.setPlayerComputerControlled(false, 0);
        hostSettings.setPlayerComputerControlled(false, 1);
        hostSettings.setPlayerName("Zo\u00eb Host", 0);
        hostSettings.setPlayerName("Guest", 1);
        host = new RecordingUserInterface();
        client = new RecordingUserInterface();
        clientSettings = new GameSettings();
        EventDecoder decoder = new EventDecoder(client.userInterface, clientSettings);
        SeatRoutingUserInterface router = new SeatRoutingUserInterface(host.userInterface);
        router.attachRemote(1, new EventEncoder(line -> {
            eventLines.add(line);
            decoder.accept(line);
        }, hostSettings));
        controller = new MainController(hostSettings);
        controller.connect(router);
        ControllerAdapter adapter = new ControllerAdapter(controller, errors::add, Runnable::run);
        hostControl = adapter.forLocalSeats(router::isRemote);
        RequestDecoder requests = new RequestDecoder(adapter.forRemoteSeat(1));
        clientControl = new RequestEncoder(line -> {
            requestLines.add(line);
            requests.accept(line);
        }, clientSettings);
        hostControl.requestNewRound();
    }

    @Test
    @DisplayName("The client mirrors the grid, the scores and the players of the host through a whole game")
    void testClientFollowsHost() {
        for (int turn = 0; turn < TURNS; turn++) {
            OptionalInt seat = controller.getActiveSeat();
            assertTrue(seat.isPresent(), "The game ended after " + turn + " turns");
            if (seat.getAsInt() == 0) {
                playTurn(hostControl, host, 0);
            } else {
                playTurn(clientControl, client, 1);
            }
            assertEquals(List.of(), errors, "No error after turn " + turn);
        }
        assertEquals(host.tilesShown, client.tilesShown, "Both sides show the same tiles");
        assertEquals("Zo\u00eb Host", clientSettings.getPlayerName(0), "The names of the host reach the client");
        assertEquals("Guest", clientSettings.getPlayerName(1));
        assertTrue(client.count("updateScore") > 0);
        assertTrue(client.count("showMeeple") > 0 || client.count("showMessage") > 0, "The turns included meeple actions");
        assertTrue(eventLines.stream().anyMatch(it -> it.startsWith("showMeeple") && (it.endsWith(" BUILDER") || it.endsWith(" PIG"))),
                "A builder or pig reached the client");
    }

    @Test
    @DisplayName("The client only gets its own hand and the end of the game")
    void testPrivacyAndGameOver() {
        for (int turn = 0; turn < 4; turn++) {
            if (controller.getActiveSeat().getAsInt() == 0) {
                playTurn(hostControl, host, 0);
            } else {
                playTurn(clientControl, client, 1);
            }
        }
        assertTrue(client.tileSelectionOwners.stream().allMatch(it -> it == 1), "Only seat 1 hands reach the client: " + client.tileSelectionOwners);
        assertTrue(eventLines.stream().noneMatch(it -> it.startsWith("showTileSelection 0 ")), "The hand of seat 0 is never sent");
        hostControl.requestAbortGame();
        assertEquals(1, client.count("showGameOver"));
        assertEquals(List.of(), errors);
    }

    @Test
    @DisplayName("The lines of both directions are plain text and every request is one of the five commands")
    void testLines() {
        playTurn(hostControl, host, 0);
        playTurn(clientControl, client, 1);
        assertTrue(eventLines.stream().allMatch(it -> it.chars().allMatch(c -> c > ' ' && c < 127 || c == ' ')));
        assertTrue(
                requestLines.stream().allMatch(it -> it.matches(
                        "(placeTile \\d+ \\d+|selectTile \\d|rotateTile (LEFT|RIGHT)|placeMeeple [A-Z_]+ (STANDARD|LARGE|MAYOR|WAGON)|skip)")),
                requestLines.toString());
    }

    // places a tile on any free spot that works, then puts a meeple on the first possible position or skips
    private void playTurn(ControllerFacade control, RecordingUserInterface ui, int seat) {
        assertTrue(placeAnyTile(control, ui), "No tile of seat " + seat + " could be placed");
        long meeplesBefore = meeplesShown();
        for (GridDirection direction : GridDirection.values()) {
            if (controller.getActiveSeat().orElse(-1) != seat || meeplesShown() > meeplesBefore) {
                return; // the turn ended, or the meeple is down while a builder gives the player a second turn
            }
            if (seat == 0) { // the host tries the builder on roads and castles and the pig on fields
                control.requestMeeplePlacement(direction, MeepleKind.STANDARD, MeepleKind.BUILDER);
                if (meeplesShown() > meeplesBefore) {
                    return;
                }
                control.requestMeeplePlacement(direction, MeepleKind.STANDARD, MeepleKind.PIG);
                if (meeplesShown() > meeplesBefore) {
                    return;
                }
            }
            control.requestMeeplePlacement(direction);
        }
        if (controller.getActiveSeat().orElse(-1) == seat && meeplesShown() == meeplesBefore) {
            control.requestSkip();
        }
    }

    private long meeplesShown() {
        return eventLines.stream().filter(it -> it.startsWith("showMeeple ")).count();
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
