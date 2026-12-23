package carcassonne.control;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import carcassonne.model.grid.GridDirection;
import carcassonne.model.terrain.RotationDirection;
import carcassonne.settings.GameSettings;

/**
 * Tests a game with a local seat 0 and a scripted remote seat 1 that plays through a restricted view of the controller.
 * The requests run directly in the test thread, so every request is finished when the call returns.
 */
class SeatFacadeTest {
    private static final int GRID = 9;
    private static final int ROTATIONS = 4;

    private final List<String> errors = new ArrayList<>();
    private RecordingUserInterface local;
    private RecordingUserInterface remote;
    private MainController controller;
    private ControllerFacade host;
    private ControllerFacade guest;

    @BeforeEach
    void setUp() {
        GameSettings settings = new GameSettings();
        settings.setAIMoveDelay(0);
        settings.setGridWidth(GRID);
        settings.setGridHeight(GRID);
        settings.setNumberOfPlayers(2);
        settings.setTileStackSeed(21L);
        settings.setPlayerComputerControlled(false, 0);
        settings.setPlayerComputerControlled(false, 1); // the remote user plays like a human
        local = new RecordingUserInterface();
        remote = new RecordingUserInterface();
        SeatRoutingUserInterface router = new SeatRoutingUserInterface(local.userInterface);
        router.attachRemote(1, remote.userInterface);
        controller = new MainController(settings);
        controller.connect(router);
        ControllerAdapter adapter = new ControllerAdapter(controller, errors::add, Runnable::run);
        host = adapter.forLocalSeats(router::isRemote);
        guest = adapter.forRemoteSeat(1);
        host.requestNewRound();
    }

    @Test
    @DisplayName("A remote seat cannot act or manage the game in the turn of another seat")
    void testRemoteSeatOutOfTurn() {
        assertEquals(OptionalInt.of(0), controller.getActiveSeat());
        assertFalse(placeAnyTile(guest), "The tile of seat 0 must not be placed by seat 1");
        guest.requestTileSelection(0);
        guest.requestTileRotation(RotationDirection.RIGHT);
        guest.requestMeeplePlacement(GridDirection.CENTER);
        guest.requestSkip();
        guest.requestNewRound();
        guest.requestAbortGame();
        assertEquals(OptionalInt.of(0), controller.getActiveSeat());
        assertEquals(1, local.tilesShown, "Only the start tile is on the grid");
        assertEquals(0, remote.count("hideTileSelection"));
        assertThrows(UnsupportedOperationException.class, guest::getSettings);
        assertEquals(List.of(), errors);
    }

    @Test
    @DisplayName("Each seat plays its own turn and the other seat's requests are ignored")
    void testTurnsAlternate() {
        assertTrue(placeAnyTile(host));
        assertEquals(OptionalInt.of(0), controller.getActiveSeat(), "The meeple of seat 0 is chosen");
        guest.requestSkip();
        assertEquals(OptionalInt.of(0), controller.getActiveSeat(), "Seat 1 cannot end the turn of seat 0");
        host.requestSkip();
        assertEquals(OptionalInt.of(1), controller.getActiveSeat());

        int tilesBefore = local.tilesShown;
        assertFalse(placeAnyTile(host), "The host must not place the tile of the remote seat");
        host.requestSkip();
        host.requestMeeplePlacement(GridDirection.CENTER);
        assertEquals(OptionalInt.of(1), controller.getActiveSeat());
        assertEquals(tilesBefore, local.tilesShown);

        assertTrue(placeAnyTile(guest));
        guest.requestSkip();
        assertEquals(OptionalInt.of(0), controller.getActiveSeat());
        assertEquals(tilesBefore + 1, remote.tilesShown, "The remote seat sees the same grid");
        assertEquals(local.tilesShown, remote.tilesShown);
        assertEquals(List.of(), errors);
    }

    @Test
    @DisplayName("The hand of a seat is only shown to that seat")
    void testTileChoiceIsPrivate() {
        placeAnyTile(host);
        host.requestSkip();
        placeAnyTile(guest);
        guest.requestSkip();
        assertEquals(List.of(0, 0), local.tileSelectionOwners);
        assertEquals(List.of(1), remote.tileSelectionOwners);
        assertEquals(List.of(0), local.meepleSelectionOwners);
        assertEquals(List.of(1), remote.meepleSelectionOwners);
    }

    @Test
    @DisplayName("Only the host can leave the game over statistics, the remote seat cannot")
    void testBetweenTurns() {
        host.requestAbortGame();
        assertEquals(OptionalInt.empty(), controller.getActiveSeat());
        guest.requestSkip();
        guest.requestNewRound();
        assertEquals(0, local.count("disableScoreboard"));
        host.requestSkip();
        assertEquals(1, local.count("disableScoreboard"));
    }

    // tries every known free spot with every rotation of the selected tile; true if a tile was placed
    private boolean placeAnyTile(ControllerFacade view) {
        int tilesBefore = local.tilesShown;
        for (List<Integer> spot : new ArrayList<>(local.freeSpots)) {
            for (int rotation = 0; rotation < ROTATIONS; rotation++) {
                view.requestTilePlacement(spot.get(0), spot.get(1));
                if (local.tilesShown > tilesBefore) {
                    return true;
                }
                view.requestTileRotation(RotationDirection.RIGHT);
            }
        }
        return false;
    }
}
