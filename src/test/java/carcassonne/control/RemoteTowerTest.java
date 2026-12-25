package carcassonne.control;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;
import java.util.function.Predicate;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import carcassonne.model.grid.GridDirection;
import carcassonne.model.terrain.RotationDirection;
import carcassonne.model.tile.Expansion;
import carcassonne.model.tile.TileType;
import carcassonne.multiplayer.EventDecoder;
import carcassonne.multiplayer.EventEncoder;
import carcassonne.multiplayer.RequestDecoder;
import carcassonne.multiplayer.RequestEncoder;
import carcassonne.settings.GameSettings;

/**
 * A game of The Tower between the host (seat 0) and a remote client (seat 1) over an in-memory link: the host places a
 * meeple, the client builds a floor on a tower next to it and captures the meeple, which the host owns. The mirror of
 * the client follows the capture with the same rules, so its supplies still match those of the host.
 */
class RemoteTowerTest {
    private static final int GRID = 9;
    private static final int ROTATIONS = 4;

    private final List<String> errors = new ArrayList<>();
    private final List<String> eventLines = new ArrayList<>();
    private RecordingUserInterface host;
    private RecordingUserInterface client;
    private MainController controller;
    private ControllerAdapter adapter;
    private ControllerFacade hostControl;
    private ControllerFacade clientControl;
    private GameSettings hostSettings;

    @BeforeEach
    void setUp() {
        hostSettings = new GameSettings();
        hostSettings.setAIMoveDelay(0);
        hostSettings.setGridWidth(GRID);
        hostSettings.setGridHeight(GRID);
        hostSettings.setNumberOfPlayers(2);
        hostSettings.setTileStackSeed(5L);
        for (TileType type : TileType.validTiles()) {
            hostSettings.getTileDistribution().setQuantity(type, 0);
        }
        Expansion.TOWER.addTo(hostSettings.getTileDistribution());
        hostSettings.setPlayerComputerControlled(false, 0);
        hostSettings.setPlayerComputerControlled(false, 1);
        host = new RecordingUserInterface();
        client = new RecordingUserInterface();
        GameSettings clientSettings = new GameSettings();
        EventDecoder decoder = new EventDecoder(client.userInterface, clientSettings);
        SeatRoutingUserInterface router = new SeatRoutingUserInterface(host.userInterface);
        router.attachRemote(1, new EventEncoder(line -> {
            eventLines.add(line);
            decoder.accept(line);
        }, hostSettings));
        controller = new MainController(hostSettings);
        controller.connect(router);
        adapter = new ControllerAdapter(controller, errors::add, Runnable::run);
        hostControl = adapter.forLocalSeats(router::isRemote);
        RequestDecoder requests = new RequestDecoder(adapter.forRemoteSeat(1));
        clientControl = new RequestEncoder(requests::accept, clientSettings);
        hostControl.requestNewRound();
    }

    // the host places a tile and a meeple, then the client places a tile next to it, builds a floor on it and captures
    private int[] playCapture() {
        int[] first = placeAnyTile(hostControl, host, spot -> true);
        assertNotNull(first, "The host could not place a tile");
        long meeplesBefore = host.count("showMeeple");
        for (GridDirection direction : GridDirection.values()) {
            if (host.count("showMeeple") == meeplesBefore) {
                hostControl.requestMeeplePlacement(direction);
            }
        }
        assertEquals(meeplesBefore + 1, host.count("showMeeple"), "The host placed a meeple");
        assertEquals(OptionalInt.of(1), controller.getActiveSeat());

        int[] second = placeAnyTile(clientControl, client, spot -> Math.abs(spot.get(0) - first[0]) + Math.abs(spot.get(1) - first[1]) == 1);
        assertNotNull(second, "The client could not place a tile next to the meeple");
        clientControl.requestTowerAction(second[0], second[1], false);
        assertEquals(OptionalInt.of(1), controller.getActiveSeat(), "The client has to choose the meeple to capture");
        clientControl.requestTilePlacement(first[0], first[1]);
        return first;
    }

    @Test
    @DisplayName("The client builds a floor and captures the meeple of the host, and both see the same supplies and floors")
    void testCaptureReachesTheClient() {
        playCapture();

        assertEquals(List.of(), errors);
        assertEquals(OptionalInt.of(0), controller.getActiveSeat(), "The capture ended the turn");
        assertEquals(1, eventLines.stream().filter(it -> it.startsWith("showCapture ")).count());
        assertEquals(1, client.count("showCapture"), "The client showed the capture");
        assertTrue(client.count("showTower") >= 1, "The client showed the floor");
        assertEquals(1, host.count("showCapture"));
        String score = eventLines.stream().filter(it -> it.startsWith("updateScore 1 ")).reduce((_, last) -> last).orElseThrow();
        assertTrue(score.endsWith(" 9"), "The seat that built a floor has 9 left: " + score);
        String captured = eventLines.stream().filter(it -> it.startsWith("updateScore 0 ")).reduce((_, last) -> last).orElseThrow();
        assertTrue(captured.endsWith(" 10"), "The other seat still has all floors: " + captured);
        assertTrue(captured.contains(" 6 "), "The captured meeple is not back in the supply of its owner: " + captured);
    }

    @Test
    @DisplayName("A player who comes back is told about the towers and the prisoners, and its mirror takes the report")
    void testReturningClientIsBroughtUpToDate() {
        playCapture();
        List<String> lateLines = new ArrayList<>();
        RecordingUserInterface late = new RecordingUserInterface();
        EventDecoder decoder = new EventDecoder(late.userInterface, new GameSettings());

        adapter.returnSeat(1, new EventEncoder(line -> {
            lateLines.add(line);
            decoder.accept(line);
        }, hostSettings), () -> true);

        assertEquals(List.of(), errors);
        assertEquals(1, lateLines.stream().filter(it -> it.startsWith("showPrisoner ")).count(), "The meeple of the host is a prisoner of seat 1");
        assertTrue(lateLines.stream().anyMatch(it -> it.startsWith("showTower ")));
        assertEquals(1, late.count("showPrisoner"));
        assertTrue(late.count("updateScore") >= 2, "The scores are checked against the supplies of the mirror");
    }

    // the line of a request after which the game must not be in a state that waits for the player any more
    private static boolean placed(RecordingUserInterface ui, int tilesBefore) {
        return ui.tilesShown > tilesBefore;
    }

    // places a tile on the first free spot that suits and returns the spot, or null if no tile fits
    private int[] placeAnyTile(ControllerFacade control, RecordingUserInterface ui, Predicate<List<Integer>> wanted) {
        int tilesBefore = host.tilesShown;
        for (List<Integer> spot : new ArrayList<>(ui.freeSpots)) {
            if (!wanted.test(spot)) {
                continue;
            }
            for (int rotation = 0; rotation < ROTATIONS; rotation++) {
                control.requestTilePlacement(spot.get(0), spot.get(1));
                if (placed(host, tilesBefore)) {
                    return new int[] {spot.get(0), spot.get(1)};
                }
                control.requestTileRotation(RotationDirection.RIGHT);
            }
        }
        return null;
    }
}
