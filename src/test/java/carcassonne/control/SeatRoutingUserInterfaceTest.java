package carcassonne.control;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import carcassonne.model.Player;
import carcassonne.model.tile.Tile;
import carcassonne.model.tile.TileType;
import carcassonne.settings.GameSettings;

/**
 * Tests that {@link SeatRoutingUserInterface} sends public events to everyone and private events only to their owner.
 */
class SeatRoutingUserInterfaceTest {
    private RecordingUserInterface local;
    private RecordingUserInterface remote;
    private SeatRoutingUserInterface router;
    private Player host;
    private Player guest;
    private final Tile tile = new Tile(TileType.Road);

    @BeforeEach
    void setUp() {
        local = new RecordingUserInterface();
        remote = new RecordingUserInterface();
        router = new SeatRoutingUserInterface(local.userInterface);
        router.attachRemote(1, remote.userInterface);
        GameSettings settings = new GameSettings();
        host = new Player(0, settings);
        guest = new Player(1, settings);
    }

    @Test
    @DisplayName("The grid, the scores and the end of the game reach every user interface")
    void testPublicEvents() {
        router.showTile(tile, 1, 2);
        router.updateScore(host);
        router.updateStackSize(10);
        router.highlightFreeSpot(3, 4);
        router.showGameOver(null);
        for (RecordingUserInterface ui : List.of(local, remote)) {
            assertEquals(List.of("showTile", "updateScore", "updateStackSize", "highlightFreeSpot", "showGameOver"), ui.calls);
        }
    }

    @Test
    @DisplayName("The tile and meeple choice of a remote seat reaches only that seat, including the updates")
    void testPrivateEventsOfRemoteSeat() {
        router.showTileSelection(guest, List.of(tile), 0);
        router.updateTileSelection(0);
        router.hideTileSelection();
        router.showMeeplePreview(tile, guest);
        router.showMeepleSelection(tile, guest);
        router.resetMeeplePreview(null);
        router.hideMeepleSelection();
        assertEquals(List.of(), local.calls);
        assertEquals(List.of("showTileSelection", "updateTileSelection", "hideTileSelection", "showMeeplePreview", "showMeepleSelection",
                "resetMeeplePreview", "hideMeepleSelection"), remote.calls);
        assertEquals(List.of(1), remote.tileSelectionOwners);
    }

    @Test
    @DisplayName("The tile and meeple choice of a local seat never reaches a remote seat")
    void testPrivateEventsOfLocalSeat() {
        router.showTileSelection(host, List.of(tile), 0);
        router.updateTileSelection(0);
        router.hideTileSelection();
        router.showMeepleSelection(tile, host);
        router.hideMeepleSelection();
        assertEquals(List.of(), remote.calls);
        assertEquals(5, local.calls.size());
        assertEquals(List.of(0), local.meepleSelectionOwners);
    }

    @Test
    @DisplayName("A hide without any choice before it goes to the local user interface")
    void testHideWithoutOwner() {
        router.hideTileSelection();
        assertEquals(List.of("hideTileSelection"), local.calls);
        assertEquals(List.of(), remote.calls);
    }

    @Test
    @DisplayName("Messages go to the active seat, and to the local user interface outside of a turn")
    void testMessages() {
        router.showMessage(MessageType.INFO, "outside");
        router.setActivePlayer(guest);
        router.showMessage(MessageType.INFO, "guest turn");
        router.setActivePlayer(host);
        router.showMessage(MessageType.INFO, "host turn");
        router.setActivePlayer(guest);
        router.showGameOver(null);
        router.showMessage(MessageType.INFO, "game over");
        assertEquals(List.of("outside", "host turn", "game over"), local.messages);
        assertEquals(List.of("guest turn"), remote.messages);
    }

    @Test
    @DisplayName("Only the local user interface is waited for")
    void testAwaitPresentation() throws InterruptedException {
        router.awaitPresentation();
        assertEquals(List.of("awaitPresentation"), local.calls);
        assertEquals(List.of(), remote.calls);
    }

    @Test
    @DisplayName("A detached seat is local again")
    void testDetach() {
        assertTrue(router.isRemote(1));
        router.detachRemote(1);
        assertFalse(router.isRemote(1));
        router.showTileSelection(guest, List.of(tile), 0);
        assertEquals(List.of("showTileSelection"), local.calls);
        assertEquals(List.of(), remote.calls);
    }
}
