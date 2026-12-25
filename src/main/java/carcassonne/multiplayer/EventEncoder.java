package carcassonne.multiplayer;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.IntStream;

import carcassonne.control.GameUserInterface;
import carcassonne.control.MessageType;
import carcassonne.model.Goods;
import carcassonne.model.Meeple;
import carcassonne.model.MeepleKind;
import carcassonne.model.Player;
import carcassonne.model.Prisoner;
import carcassonne.model.Round;
import carcassonne.model.grid.GridDirection;
import carcassonne.model.grid.GridSpot;
import carcassonne.model.terrain.TerrainType;
import carcassonne.model.tile.Tile;
import carcassonne.settings.GameSettings;
import carcassonne.settings.PlayerColor;

/**
 * The user interface of one remote seat on the host: it turns every event of the game into a line of the protocol and
 * gives the line to the transport. It only writes what the seat may know. The lines are read by an
 * {@link EventDecoder}. Register it with {@link carcassonne.control.SeatRoutingUserInterface#attachRemote}.
 */
public final class EventEncoder implements GameUserInterface {
    /** The longest player name that is sent, in characters. Longer names are cut. */
    static final int MAX_NAME_LENGTH = 100;
    /** The longest message text that is sent, in characters. Longer texts are cut. */
    static final int MAX_MESSAGE_LENGTH = 300;

    private final Consumer<String> transport;
    private final GameSettings settings;
    private List<Tile> shownTiles = List.of();

    /**
     * Creates the encoder.
     * @param transport receives the lines, one call per line. It must not block.
     * @param settings are the settings of the host, whose grid size and rules the remote game needs.
     */
    public EventEncoder(Consumer<String> transport, GameSettings settings) {
        this.transport = transport;
        this.settings = settings;
    }

    @Override
    public void resetGrid() {
        send(Commands.RESET_GRID);
    }

    @Override
    public void rebuildGrid() {
        send(Commands.REBUILD_GRID, settings.getGridWidth(), settings.getGridHeight(), settings.isAllowingEnclaves());
    }

    @Override
    public void showTile(Tile tile, int x, int y) {
        send(Commands.SHOW_TILE, tile.getType(), tile.getRotation(), x, y);
    }

    @Override
    public void highlightFreeSpot(int x, int y) {
        send(Commands.HIGHLIGHT_FREE_SPOT, x, y);
    }

    @Override
    public void highlightPlacement(int x, int y) {
        send(Commands.HIGHLIGHT_PLACEMENT, x, y);
    }

    @Override
    public void resetPlacementHighlights(Player player) {
        send(Commands.RESET_PLACEMENT_HIGHLIGHTS, player.getNumber());
    }

    @Override
    public void showMeeple(Tile tile, GridDirection position, Player owner) {
        Meeple meeple = tile.getMeeple();
        List<Object> tokens = new ArrayList<>();
        tokens.addAll(List.of(Commands.SHOW_MEEPLE, tile.getGridSpot().getX(), tile.getGridSpot().getY(), position, owner.getNumber()));
        tokens.add(meeple != null ? meeple.getKind() : MeepleKind.STANDARD);
        if (meeple != null && meeple.getCompanion() != null) {
            tokens.add(meeple.getCompanion().getKind());
        }
        send(tokens);
    }

    @Override
    public void removeMeeple(int x, int y) {
        send(Commands.REMOVE_MEEPLE, x, y);
    }

    @Override
    public void showGold(Tile tile, int ingots) {
        send(Commands.SHOW_GOLD, tile.getGridSpot().getX(), tile.getGridSpot().getY(), ingots);
    }

    @Override
    public void showTower(Tile tile) {
        List<Object> tokens = new ArrayList<>(
                List.of(Commands.SHOW_TOWER, tile.getGridSpot().getX(), tile.getGridSpot().getY(), tile.getTowerFloors()));
        if (tile.getTowerMeeple() != null) {
            tokens.add(tile.getTowerMeeple().getOwner().getNumber());
            tokens.add(tile.getTowerMeeple().getKind());
        }
        send(tokens);
    }

    @Override
    public void showCapture(Tile tile, boolean onTower, Player jailer) {
        send(Commands.SHOW_CAPTURE, tile.getGridSpot().getX(), tile.getGridSpot().getY(), onTower, jailer.getNumber());
    }

    @Override
    public void showRansom(Player payer, Player jailer, MeepleKind kind) {
        send(Commands.SHOW_RANSOM, payer.getNumber(), jailer.getNumber(), kind);
    }

    @Override
    public void showPrisoner(Player jailer, Prisoner prisoner) {
        send(Commands.SHOW_PRISONER, jailer.getNumber(), prisoner.owner().getNumber(), prisoner.kind());
    }

    @Override
    public void showMeeplePreview(Tile tile, Player player) {
        send(Commands.SHOW_MEEPLE_PREVIEW, tile.getGridSpot().getX(), tile.getGridSpot().getY(), player.getNumber());
    }

    @Override
    public void resetMeeplePreview(GridSpot spot) {
        send(Commands.RESET_MEEPLE_PREVIEW, spot.getX(), spot.getY());
    }

    @Override
    public void setActivePlayer(Player player) {
        send(Commands.SET_ACTIVE_PLAYER, player.getNumber());
    }

    @Override
    public void rebuildScoreboard(int playerCount) {
        List<Object> tokens = new ArrayList<>(List.of(Commands.REBUILD_SCOREBOARD, playerCount, settings.getGridWidth(), settings.getGridHeight(),
                settings.isAllowingEnclaves(), settings.isAllowingFortifying(), settings.getSplitPatternScore()));
        for (TerrainType terrain : TerrainType.basicTerrain()) {
            tokens.add(settings.getMeepleRule(terrain));
        }
        for (int seat = 0; seat < playerCount; seat++) {
            addPlayerLook(tokens, settings.getPlayerName(seat), settings.getPlayerColor(seat));
        }
        send(tokens);
    }

    @Override
    public void updateScore(Player player) {
        List<Object> tokens = new ArrayList<>(List.of(Commands.UPDATE_SCORE, player.getNumber(), player.getScore(), player.getFreeMeeples()));
        addPlayerLook(tokens, player.getName(), player.getColor());
        // the optional parts follow each other, so a part is sent whenever a later one is
        boolean floors = settings.isTowerEnabled();
        boolean gold = floors || player.getGold() > 0;
        boolean holds = gold || player.hasKing() || player.hasRobber();
        if (holds || Arrays.stream(Goods.values()).anyMatch(it -> player.getGoodsCount(it) > 0)) {
            for (Goods kind : Goods.values()) {
                tokens.add(player.getGoodsCount(kind));
            }
        }
        if (holds) {
            tokens.add(player.hasKing());
            tokens.add(player.hasRobber());
        }
        if (gold) {
            tokens.add(player.getGold());
        }
        if (floors) {
            tokens.add(player.getTowerFloors());
        }
        send(tokens);
    }

    @Override
    public void updateStackSize(int stackSize) {
        send(Commands.UPDATE_STACK_SIZE, stackSize);
    }

    @Override
    public void disableScoreboard() {
        send(Commands.DISABLE_SCOREBOARD);
    }

    @Override
    public void showTileSelection(Player player, List<Tile> tiles, int selectedIndex) {
        shownTiles = List.copyOf(tiles);
        List<Object> tokens = new ArrayList<>(List.of(Commands.SHOW_TILE_SELECTION, player.getNumber(), selectedIndex, tiles.size()));
        for (Tile tile : tiles) {
            tokens.add(tile.getType());
            tokens.add(tile.getRotation());
        }
        send(tokens);
    }

    @Override
    public void updateTileSelection(int selectedIndex) {
        send(Commands.UPDATE_TILE_SELECTION, selectedIndex, shownTiles.get(selectedIndex).getRotation());
    }

    @Override
    public void hideTileSelection() {
        send(Commands.HIDE_TILE_SELECTION);
    }

    @Override
    public void showMeepleSelection(Tile tile, Player player) {
        send(Commands.SHOW_MEEPLE_SELECTION, tile.getGridSpot().getX(), tile.getGridSpot().getY(), player.getNumber());
    }

    @Override
    public void hideMeepleSelection() {
        send(Commands.HIDE_MEEPLE_SELECTION);
    }

    @Override
    public void showGameOver(Round round) {
        List<Object> tokens = new ArrayList<>(List.of(Commands.SHOW_GAME_OVER, round.getPlayerCount()));
        for (int seat = 0; seat < round.getPlayerCount(); seat++) {
            for (TerrainType terrain : TerrainType.basicTerrain()) {
                tokens.add(round.getPlayer(seat).getTerrainScore(terrain));
            }
        }
        if (IntStream.range(0, round.getPlayerCount()).anyMatch(it -> round.getPlayer(it).getTerrainScore(TerrainType.OTHER) != 0)) {
            for (int seat = 0; seat < round.getPlayerCount(); seat++) { // the points of goods, gold and ransom, only in games that have them
                tokens.add(round.getPlayer(seat).getTerrainScore(TerrainType.OTHER));
            }
        }
        send(tokens);
    }

    @Override
    public void closeGameOver() {
        send(Commands.CLOSE_GAME_OVER);
    }

    @Override
    public void showMessage(MessageType type, String text) {
        send(Commands.SHOW_MESSAGE, type, cut(text, MAX_MESSAGE_LENGTH));
    }

    private static void addPlayerLook(List<Object> tokens, String name, PlayerColor color) {
        tokens.add(cut(name, MAX_NAME_LENGTH));
        tokens.add(color.red());
        tokens.add(color.green());
        tokens.add(color.blue());
    }

    private static String cut(String text, int maximumLength) {
        if (text.length() <= maximumLength) {
            return text;
        }
        int end = maximumLength;
        if (Character.isHighSurrogate(text.charAt(end - 1))) {
            end--; // do not split a character
        }
        return text.substring(0, end);
    }

    private void send(Object... tokens) {
        send(List.of(tokens));
    }

    private void send(List<Object> tokens) {
        transport.accept(Wire.join(tokens));
    }
}
