package carcassonne.control;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import carcassonne.model.terrain.RotationDirection;
import carcassonne.model.tile.Expansion;
import carcassonne.model.tile.TileType;
import carcassonne.multiplayer.EventDecoder;
import carcassonne.multiplayer.EventEncoder;
import carcassonne.multiplayer.RequestDecoder;
import carcassonne.multiplayer.RequestEncoder;
import carcassonne.settings.GameSettings;

/**
 * A game of The Gold Mines between the host (seat 0) and a remote client (seat 1) over an in-memory link: the stack
 * holds only the gold tiles, so every turn places two ingots, and the client chooses the tile of its second ingot with
 * the same request that places a tile.
 */
class RemoteGoldTest {
    private static final int GRID = 9;
    private static final int ROTATIONS = 4;
    private static final int TURNS = 6;

    private final List<String> errors = new ArrayList<>();
    private final List<String> eventLines = new ArrayList<>();
    private RecordingUserInterface host;
    private RecordingUserInterface client;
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
        for (TileType type : TileType.validTiles()) {
            hostSettings.getTileDistribution().setQuantity(type, 0);
        }
        Expansion.GOLD_MINES.addTo(hostSettings.getTileDistribution());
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
        ControllerAdapter adapter = new ControllerAdapter(controller, errors::add, Runnable::run);
        hostControl = adapter.forLocalSeats(router::isRemote);
        RequestDecoder requests = new RequestDecoder(adapter.forRemoteSeat(1));
        clientControl = new RequestEncoder(requests::accept, clientSettings);
        hostControl.requestNewRound();
    }

    @Test
    @DisplayName("Both players choose the tile of the second ingot through the usual click request, and the client sees every ingot")
    void testIngotsReachTheClient() {
        for (int turn = 0; turn < TURNS; turn++) {
            OptionalInt seat = controller.getActiveSeat();
            assertTrue(seat.isPresent(), "The game ended after " + turn + " turns");
            ControllerFacade control = seat.getAsInt() == 0 ? hostControl : clientControl;
            RecordingUserInterface ui = seat.getAsInt() == 0 ? host : client;
            assertTrue(placeAnyTile(control, ui), "No tile of seat " + seat.getAsInt() + " could be placed");
            long ingots = showGoldLines();
            assertEquals(1, ingots - turn * 2L, "The first ingot is shown once the tile is placed, turn " + turn);
            chooseSecondIngot(control);
            assertEquals(2, showGoldLines() - turn * 2L, "The second ingot is shown after the choice, turn " + turn);
            control.requestSkip();
            assertEquals(List.of(), errors, "No error after turn " + turn);
        }
        assertEquals(eventLines.stream().filter(it -> it.startsWith("showGold ")).count(), client.count("showGold"),
                "The client got every ingot line");
    }

    // the lines that put an ingot on a tile, not the ones that clear the tile of a completed feature
    private long showGoldLines() {
        return eventLines.stream().filter(it -> it.startsWith("showGold ") && !it.endsWith(" 0")).count();
    }

    // clicks every spot of the grid until the game takes one as the tile for the second ingot
    private void chooseSecondIngot(ControllerFacade control) {
        long before = showGoldLines();
        for (int x = 0; x < GRID && showGoldLines() == before; x++) {
            for (int y = 0; y < GRID && showGoldLines() == before; y++) {
                control.requestTilePlacement(x, y);
            }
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
