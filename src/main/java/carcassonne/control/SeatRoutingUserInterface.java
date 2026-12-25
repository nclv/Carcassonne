package carcassonne.control;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentSkipListMap;

import carcassonne.model.MeepleKind;
import carcassonne.model.Player;
import carcassonne.model.Prisoner;
import carcassonne.model.Round;
import carcassonne.model.grid.GridDirection;
import carcassonne.model.grid.GridSpot;
import carcassonne.model.tile.Tile;

/**
 * The user interface of the host of a game with remote seats. It forwards what the game logic reports to the local user
 * interface and to one user interface per remote seat, and keeps what only the active player may see to that player:
 * <ul>
 * <li>Everything about the shared grid, the scores, the stack size and the end of the game goes to all of them.</li>
 * <li>The tile choice (the hand of tiles) and the meeple choice and preview go only to the user interface of the seat
 * they belong to. The updates and hides that follow go to the same seat.</li>
 * <li>A message goes to the user interface of the active seat, or to the local one outside of a turn. A warning that
 * the host provoked during the turn of a remote seat therefore reaches that seat.</li>
 * <li>Waiting for the presentation only waits for the local user interface.</li>
 * </ul>
 * A seat without a remote user interface is local. The events carry {@link Player} and {@link Round} objects, which
 * include the hands of tiles: a remote user interface must send only the public parts (name, colour, score, meeples)
 * and never the objects themselves. Like every {@link GameUserInterface}, remote ones are called on the game logic
 * thread and must neither block nor throw.
 */
public final class SeatRoutingUserInterface implements GameUserInterface {
    private static final int NO_SEAT = -1;

    private final GameUserInterface local;
    private final Map<Integer, GameUserInterface> remotes = new ConcurrentSkipListMap<>();
    private volatile int privateSeat = NO_SEAT; // the seat that last got a private event
    private volatile int activeSeat = NO_SEAT;

    /**
     * Creates the router.
     * @param local is the user interface of the host.
     */
    public SeatRoutingUserInterface(GameUserInterface local) {
        this.local = local;
    }

    /**
     * Gives a seat to a remote user interface. Its events start with the next one the game logic reports, so the remote
     * user interface must be brought up to date by other means before the game continues.
     * @param seat is the number of the player of the seat.
     * @param remote is the user interface of the remote user.
     */
    public void attachRemote(int seat, GameUserInterface remote) {
        remotes.put(seat, remote);
    }

    /**
     * Gives a seat back to the local user interface.
     * @param seat is the number of the player of the seat.
     */
    public void detachRemote(int seat) {
        remotes.remove(seat);
    }

    /**
     * Tells whether a seat is played through a remote user interface.
     * @param seat is the number of the player of the seat.
     * @return true if it is remote.
     */
    public boolean isRemote(int seat) {
        return remotes.containsKey(seat);
    }

    @Override
    public void resetGrid() {
        activeSeat = NO_SEAT;
        privateSeat = NO_SEAT;
        local.resetGrid();
        remotes.values().forEach(GameUserInterface::resetGrid);
    }

    @Override
    public void rebuildGrid() {
        local.rebuildGrid();
        remotes.values().forEach(GameUserInterface::rebuildGrid);
    }

    @Override
    public void showTile(Tile tile, int x, int y) {
        local.showTile(tile, x, y);
        remotes.values().forEach(it -> it.showTile(tile, x, y));
    }

    @Override
    public void highlightFreeSpot(int x, int y) {
        local.highlightFreeSpot(x, y);
        remotes.values().forEach(it -> it.highlightFreeSpot(x, y));
    }

    @Override
    public void highlightPlacement(int x, int y) {
        local.highlightPlacement(x, y);
        remotes.values().forEach(it -> it.highlightPlacement(x, y));
    }

    @Override
    public void resetPlacementHighlights(Player player) {
        local.resetPlacementHighlights(player);
        remotes.values().forEach(it -> it.resetPlacementHighlights(player));
    }

    @Override
    public void showMeeple(Tile tile, GridDirection position, Player owner) {
        local.showMeeple(tile, position, owner);
        remotes.values().forEach(it -> it.showMeeple(tile, position, owner));
    }

    @Override
    public void removeMeeple(int x, int y) {
        local.removeMeeple(x, y);
        remotes.values().forEach(it -> it.removeMeeple(x, y));
    }

    @Override
    public void showGold(Tile tile, int ingots) {
        local.showGold(tile, ingots);
        remotes.values().forEach(it -> it.showGold(tile, ingots));
    }

    @Override
    public void showTower(Tile tile) {
        local.showTower(tile);
        remotes.values().forEach(it -> it.showTower(tile));
    }

    @Override
    public void showCapture(Tile tile, boolean onTower, Player jailer) {
        local.showCapture(tile, onTower, jailer);
        remotes.values().forEach(it -> it.showCapture(tile, onTower, jailer));
    }

    @Override
    public void showRansom(Player payer, Player jailer, MeepleKind kind) {
        local.showRansom(payer, jailer, kind);
        remotes.values().forEach(it -> it.showRansom(payer, jailer, kind));
    }

    @Override
    public void showPrisoner(Player jailer, Prisoner prisoner) {
        local.showPrisoner(jailer, prisoner);
        remotes.values().forEach(it -> it.showPrisoner(jailer, prisoner));
    }

    @Override
    public void showMeeplePreview(Tile tile, Player player) {
        privateSeat = player.getNumber();
        seatOf(player.getNumber()).showMeeplePreview(tile, player);
    }

    @Override
    public void resetMeeplePreview(GridSpot spot) {
        seatOf(privateSeat).resetMeeplePreview(spot);
    }

    @Override
    public void setActivePlayer(Player player) {
        activeSeat = player.getNumber();
        local.setActivePlayer(player);
        remotes.values().forEach(it -> it.setActivePlayer(player));
    }

    @Override
    public void rebuildScoreboard(int playerCount) {
        activeSeat = NO_SEAT;
        privateSeat = NO_SEAT;
        local.rebuildScoreboard(playerCount);
        remotes.values().forEach(it -> it.rebuildScoreboard(playerCount));
    }

    @Override
    public void updateScore(Player player) {
        local.updateScore(player);
        remotes.values().forEach(it -> it.updateScore(player));
    }

    @Override
    public void updateStackSize(int stackSize) {
        local.updateStackSize(stackSize);
        remotes.values().forEach(it -> it.updateStackSize(stackSize));
    }

    @Override
    public void disableScoreboard() {
        local.disableScoreboard();
        remotes.values().forEach(GameUserInterface::disableScoreboard);
    }

    @Override
    public void showTileSelection(Player player, List<Tile> tiles, int selectedIndex) {
        privateSeat = player.getNumber();
        seatOf(player.getNumber()).showTileSelection(player, tiles, selectedIndex);
    }

    @Override
    public void updateTileSelection(int selectedIndex) {
        seatOf(privateSeat).updateTileSelection(selectedIndex);
    }

    @Override
    public void hideTileSelection() {
        seatOf(privateSeat).hideTileSelection();
    }

    @Override
    public void showMeepleSelection(Tile tile, Player player) {
        privateSeat = player.getNumber();
        seatOf(player.getNumber()).showMeepleSelection(tile, player);
    }

    @Override
    public void hideMeepleSelection() {
        seatOf(privateSeat).hideMeepleSelection();
    }

    @Override
    public void showGameOver(Round round) {
        activeSeat = NO_SEAT;
        privateSeat = NO_SEAT;
        local.showGameOver(round);
        remotes.values().forEach(it -> it.showGameOver(round));
    }

    @Override
    public void closeGameOver() {
        local.closeGameOver();
        remotes.values().forEach(GameUserInterface::closeGameOver);
    }

    @Override
    public void showMessage(MessageType type, String text) {
        seatOf(activeSeat).showMessage(type, text);
    }

    @Override
    public void awaitPresentation() throws InterruptedException {
        local.awaitPresentation();
    }

    // the remote user interface of the seat, or the local one for local seats and for no seat at all
    private GameUserInterface seatOf(int seat) {
        return remotes.getOrDefault(seat, local);
    }
}
