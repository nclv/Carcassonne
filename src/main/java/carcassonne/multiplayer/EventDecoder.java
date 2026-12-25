package carcassonne.multiplayer;

import java.util.ArrayList;
import java.util.List;

import carcassonne.control.GameUserInterface;
import carcassonne.control.MessageType;
import carcassonne.model.Goods;
import carcassonne.model.Meeple;
import carcassonne.model.MeepleKind;
import carcassonne.model.Player;
import carcassonne.model.Prisoner;
import carcassonne.model.Round;
import carcassonne.model.Tower;
import carcassonne.model.grid.Grid;
import carcassonne.model.grid.GridDirection;
import carcassonne.model.grid.GridSpot;
import carcassonne.model.terrain.TerrainType;
import carcassonne.model.tile.Tile;
import carcassonne.model.tile.TileRotation;
import carcassonne.model.tile.TileStack;
import carcassonne.model.tile.TileType;
import carcassonne.settings.GameSettings;
import carcassonne.settings.PlayerColor;

/**
 * The client side of the protocol: it reads the lines of an {@link EventEncoder} and calls the matching method of a
 * {@link GameUserInterface}, for example the Swing user interface. Views need more than the events (for instance which
 * spots on a tile can take a meeple), so the decoder keeps a mirror of the game that it rebuilds from the public
 * events: the grid with its tiles and meeples, and the players. The mirror contains no hidden information. The host is
 * trusted for the game, but every line is still checked, and any line that does not fit the mirror is a
 * {@link ProtocolException}. Lines must be given one at a time from a single thread.
 */
public final class EventDecoder {
    private static final int MIN_GRID_SIZE = 3;
    private static final int MAX_GRID_SIZE = 99;
    private static final int MAX_NAME_LENGTH = EventEncoder.MAX_NAME_LENGTH;
    private static final int MAX_MESSAGE_LENGTH = EventEncoder.MAX_MESSAGE_LENGTH;
    private static final int MAX_SCORE = 1_000_000;
    private static final int MAX_STACK_SIZE = 10_000;
    private static final int MAX_FLOORS = 60;
    private static final int COLOR_LIMIT = 255;

    private final GameUserInterface target;
    private final GameSettings settings;
    private Grid grid;
    private Round round;
    private List<Tile> selection = List.of();

    /**
     * Creates the decoder.
     * @param target is the user interface that presents the game. It receives the model objects of the mirror.
     * @param settings are the settings of this client. The decoder sets the rules, the grid size, the names and the colors
     * of the host in them, because the views read them from there.
     */
    public EventDecoder(GameUserInterface target, GameSettings settings) {
        this.target = target;
        this.settings = settings;
    }

    /**
     * Applies one event line.
     * @param line is the line without a line break.
     * @throws ProtocolException if the line is not valid or does not fit the state of the game.
     */
    public void accept(String line) {
        Fields fields = new Fields(line);
        try {
            handle(fields);
        } catch (IllegalArgumentException | IllegalStateException exception) { // the model refused what the host reported
            throw new ProtocolException("The event does not fit the game: " + exception.getMessage(), exception);
        }
    }

    /**
     * Remembers the name of a seat that the host told in a chat message, before the game tells the names.
     * @param seat is the number of the player of the seat.
     * @param received is the name as the host wrote it, which is cleaned.
     */
    public void rememberName(int seat, String received) {
        String name = Admission.cleanName(received);
        if (!name.isEmpty() && seat >= 0 && seat < GameSettings.MAXIMAL_PLAYERS && !name.equals(settings.getPlayerName(seat))) {
            settings.setPlayerName(name, seat);
        }
    }

    private void handle(Fields fields) {
        String command = fields.command();
        switch (command) {
            case Commands.RESET_GRID -> {
                fields.finish();
                grid = newGrid();
                target.resetGrid();
            }
            case Commands.REBUILD_GRID -> rebuildGrid(fields);
            case Commands.SHOW_TILE -> showTile(fields);
            case Commands.HIGHLIGHT_FREE_SPOT -> {
                GridSpot spot = spot(fields);
                fields.finish();
                target.highlightFreeSpot(spot.getX(), spot.getY());
            }
            case Commands.HIGHLIGHT_PLACEMENT -> {
                GridSpot spot = spot(fields);
                fields.finish();
                target.highlightPlacement(spot.getX(), spot.getY());
            }
            case Commands.RESET_PLACEMENT_HIGHLIGHTS -> {
                Player player = player(fields);
                fields.finish();
                target.resetPlacementHighlights(player);
            }
            case Commands.SHOW_MEEPLE -> showMeeple(fields);
            case Commands.REMOVE_MEEPLE -> removeMeeple(fields);
            case Commands.SHOW_GOLD -> showGold(fields);
            case Commands.SHOW_TOWER -> showTower(fields);
            case Commands.SHOW_CAPTURE -> showCapture(fields);
            case Commands.SHOW_RANSOM -> showRansom(fields);
            case Commands.SHOW_PRISONER -> showPrisoner(fields);
            case Commands.SHOW_MEEPLE_PREVIEW -> {
                Tile tile = placedTile(fields);
                Player player = player(fields);
                fields.finish();
                target.showMeeplePreview(tile, player);
            }
            case Commands.RESET_MEEPLE_PREVIEW -> {
                GridSpot spot = spot(fields);
                fields.finish();
                target.resetMeeplePreview(spot);
            }
            case Commands.SET_ACTIVE_PLAYER -> {
                Player player = player(fields);
                fields.finish();
                target.setActivePlayer(player);
            }
            case Commands.REBUILD_SCOREBOARD -> rebuildScoreboard(fields);
            case Commands.BATCH -> batch(fields);
            case Commands.UPDATE_SCORE -> updateScore(fields);
            case Commands.UPDATE_STACK_SIZE -> {
                int size = fields.integer(0, MAX_STACK_SIZE);
                fields.finish();
                target.updateStackSize(size);
            }
            case Commands.DISABLE_SCOREBOARD -> {
                fields.finish();
                target.disableScoreboard();
            }
            case Commands.SHOW_TILE_SELECTION -> showTileSelection(fields);
            case Commands.UPDATE_TILE_SELECTION -> updateTileSelection(fields);
            case Commands.HIDE_TILE_SELECTION -> {
                fields.finish();
                target.hideTileSelection();
            }
            case Commands.SHOW_MEEPLE_SELECTION -> {
                Tile tile = placedTile(fields);
                Player player = player(fields);
                fields.finish();
                target.showMeepleSelection(tile, player);
            }
            case Commands.HIDE_MEEPLE_SELECTION -> {
                fields.finish();
                target.hideMeepleSelection();
            }
            case Commands.SHOW_GAME_OVER -> showGameOver(fields);
            case Commands.CLOSE_GAME_OVER -> {
                fields.finish();
                target.closeGameOver();
            }
            case Commands.SHOW_MESSAGE -> {
                MessageType type = fields.enumeration(MessageType.class);
                String text = Plain.noMarkup(fields.text(0, MAX_MESSAGE_LENGTH));
                fields.finish();
                target.showMessage(type, text);
            }
            default -> throw new ProtocolException("Unknown event: " + command);
        }
    }

    // each token is one complete event line, which is applied as if it had arrived alone
    private void batch(Fields fields) {
        int count = fields.remaining();
        for (int i = 0; i < count; i++) {
            String line = fields.text(1, Wire.MAX_LINE_LENGTH);
            if (line.equals(Commands.BATCH) || line.startsWith(Commands.BATCH + " ")) {
                throw new ProtocolException("A batch cannot contain a batch.");
            }
            accept(line);
        }
        fields.finish();
    }

    private void rebuildGrid(Fields fields) {
        int width = fields.integer(MIN_GRID_SIZE, MAX_GRID_SIZE);
        int height = fields.integer(MIN_GRID_SIZE, MAX_GRID_SIZE);
        boolean enclaves = fields.bool();
        fields.finish();
        settings.setGridWidth(width);
        settings.setGridHeight(height);
        settings.setAllowEnclaves(enclaves);
        if (grid == null || grid.getWidth() != width || grid.getHeight() != height) {
            grid = newGrid();
        }
        target.rebuildGrid();
    }

    private void showTile(Fields fields) {
        TileType type = fields.enumeration(TileType.class);
        TileRotation rotation = fields.enumeration(TileRotation.class);
        GridSpot spot = spot(fields);
        fields.finish();
        if (type == TileType.Null) {
            throw new ProtocolException("A tile of the null type cannot be placed.");
        }
        Tile tile;
        if (spot == requireGrid().getFoundation()) {
            if (spot.getTile().getType() != type) {
                spot.forcePlacement(new Tile(type)); // the host started with another tile, such as the spring of the river
            }
            tile = spot.getTile(); // the grid places the start tile itself
        } else {
            tile = new Tile(type);
            tile.rotateTo(rotation);
            if (!grid.place(spot.getX(), spot.getY(), tile)) {
                throw new ProtocolException("The tile cannot be placed on (" + spot.getX() + ", " + spot.getY() + ").");
            }
        }
        target.showTile(tile, spot.getX(), spot.getY());
    }

    private void showMeeple(Fields fields) {
        Tile tile = placedTile(fields);
        GridDirection position = fields.enumeration(GridDirection.class);
        Player owner = player(fields);
        MeepleKind kind = fields.enumeration(MeepleKind.class);
        MeepleKind companion = fields.remaining() > 0 ? fields.enumeration(MeepleKind.class) : null;
        fields.finish();
        if (companion != null && !companion.isCompanion()) {
            throw new ProtocolException("A " + companion + " is not a builder or a pig.");
        }
        Meeple existing = tile.getMeeple();
        if (existing != null && existing.getOwner() == owner && existing.getPosition() == position && existing.getKind() == kind) {
            // the meeple stays, but its builder or pig changed
            Meeple old = existing.detachCompanion();
            if (old != null) {
                owner.returnMeeple(old);
            }
            if (companion != null) {
                owner.grantSpecialMeeple(companion);
                existing.setCompanion(owner.getMeeple(companion));
            }
        } else {
            owner.grantSpecialMeeple(kind); // the guest has not seen the tile distribution of the host
            if (companion != null) {
                owner.grantSpecialMeeple(companion);
            }
            tile.placeMeeple(owner, position, kind, companion, settings);
        }
        target.showMeeple(tile, position, owner);
    }

    private void removeMeeple(Fields fields) {
        GridSpot spot = spot(fields);
        fields.finish();
        if (spot.isFree()) {
            throw new ProtocolException("There is no tile on (" + spot.getX() + ", " + spot.getY() + ").");
        }
        spot.getTile().removeMeeple();
        target.removeMeeple(spot.getX(), spot.getY());
    }

    private void showGold(Fields fields) {
        Tile tile = placedTile(fields);
        int ingots = fields.integer(0, Round.GOLD_SUPPLY);
        fields.finish();
        tile.takeGoldIngots();
        for (int ingot = 0; ingot < ingots; ingot++) {
            tile.addGoldIngot();
        }
        target.showGold(tile, ingots);
    }

    // the floors and the meeple of a tower; floors are only added, and a meeple only closes a tower with floors
    private void showTower(Fields fields) {
        Tile tile = placedTile(fields);
        int floors = fields.integer(0, MAX_FLOORS);
        Player owner = fields.remaining() > 0 ? player(fields) : null;
        MeepleKind kind = owner != null ? fields.enumeration(MeepleKind.class) : null;
        fields.finish();
        if (!tile.hasTowerFoundation()) {
            throw new ProtocolException("There is no tower on " + tile.getType() + ".");
        }
        if (floors < tile.getTowerFloors()) {
            throw new ProtocolException("A tower does not lose floors.");
        }
        while (tile.getTowerFloors() < floors) {
            tile.addTowerFloor();
        }
        if (kind != null && tile.getTowerMeeple() == null) {
            owner.grantSpecialMeeple(kind); // the guest has not seen the tile distribution of the host
            tile.placeTowerMeeple(owner.getMeeple(kind));
        }
        target.showTower(tile);
    }

    // the host captured a meeple: the mirror follows the same rules, so the exchange of prisoners is the same
    private void showCapture(Fields fields) {
        Tile tile = placedTile(fields);
        boolean onTower = fields.bool();
        Player jailer = player(fields);
        fields.finish();
        Tower.capture(requireGrid(), new Tower.Capture(tile.getGridSpot().getX(), tile.getGridSpot().getY(), onTower), jailer);
        target.showCapture(tile, onTower, jailer);
    }

    private void showRansom(Fields fields) {
        Player payer = player(fields);
        Player jailer = player(fields);
        MeepleKind kind = fields.enumeration(MeepleKind.class);
        fields.finish();
        if (!Tower.buyBack(payer, jailer, kind)) {
            throw new ProtocolException("Seat " + payer.getNumber() + " cannot buy back a " + kind + " from seat " + jailer.getNumber() + ".");
        }
        target.showRansom(payer, jailer, kind);
    }

    // a prisoner that was captured before the mirror joined the game
    private void showPrisoner(Fields fields) {
        Player jailer = player(fields);
        Player owner = player(fields);
        MeepleKind kind = fields.enumeration(MeepleKind.class);
        fields.finish();
        if (!Tower.isCapturable(kind) || owner == jailer) {
            throw new ProtocolException(
                    "A " + kind + " of seat " + owner.getNumber() + " cannot be the prisoner of seat " + jailer.getNumber() + ".");
        }
        Prisoner prisoner = new Prisoner(owner, kind);
        owner.giveUpToCaptivity(kind);
        jailer.addPrisoner(prisoner);
        target.showPrisoner(jailer, prisoner);
    }

    private void rebuildScoreboard(Fields fields) {
        int playerCount = fields.integer(2, GameSettings.MAXIMAL_PLAYERS);
        int width = fields.integer(MIN_GRID_SIZE, MAX_GRID_SIZE);
        int height = fields.integer(MIN_GRID_SIZE, MAX_GRID_SIZE);
        boolean enclaves = fields.bool();
        boolean fortifying = fields.bool();
        boolean split = fields.bool();
        List<Boolean> meepleRules = new ArrayList<>();
        for (int i = 0; i < TerrainType.basicTerrain().size(); i++) {
            meepleRules.add(fields.bool());
        }
        String[] names = new String[playerCount];
        PlayerColor[] colors = new PlayerColor[playerCount];
        for (int seat = 0; seat < playerCount; seat++) {
            names[seat] = fields.text(1, MAX_NAME_LENGTH);
            colors[seat] = color(fields);
        }
        fields.finish();
        settings.setNumberOfPlayers(playerCount);
        settings.setGridWidth(width);
        settings.setGridHeight(height);
        settings.setAllowEnclaves(enclaves);
        settings.setAllowFortifying(fortifying);
        settings.setSplitPatternScore(split);
        for (int i = 0; i < meepleRules.size(); i++) {
            TerrainType terrain = TerrainType.basicTerrain().get(i);
            if (settings.getMeepleRule(terrain) != meepleRules.get(i)) {
                settings.toggleMeepleRule(terrain);
            }
        }
        for (int seat = 0; seat < playerCount; seat++) {
            updateLook(seat, names[seat], colors[seat]);
        }
        grid = newGrid();
        round = newRound(playerCount);
        selection = List.of();
        target.rebuildScoreboard(playerCount);
    }

    private void updateScore(Fields fields) {
        Player player = player(fields);
        int score = fields.integer(0, MAX_SCORE);
        int freeMeeples = fields.integer(0, GameSettings.MAXIMAL_MEEPLES);
        String name = fields.text(1, MAX_NAME_LENGTH);
        PlayerColor color = color(fields);
        int[] goods = null;
        if (fields.remaining() > 0) {
            goods = new int[Goods.values().length];
            for (int i = 0; i < goods.length; i++) {
                goods[i] = fields.integer(0, MAX_SCORE);
            }
        }
        boolean[] holds = {false, false};
        if (fields.remaining() > 0) {
            holds[0] = fields.bool();
            holds[1] = fields.bool();
        }
        int gold = fields.remaining() > 0 ? fields.integer(0, Round.GOLD_SUPPLY) : 0;
        int floors = fields.remaining() > 0 ? fields.integer(0, MAX_FLOORS) : -1; // -1: the game has no towers
        fields.finish();
        if (player.getFreeMeeples() != freeMeeples) {
            throw new ProtocolException("The mirror has " + player.getFreeMeeples() + " free meeples for seat " + player.getNumber()
                    + " but the host has " + freeMeeples + ".");
        }
        player.setKing(holds[0]);
        player.setRobber(holds[1]);
        if (floors >= 0) {
            player.setTowerFloors(floors);
        }
        player.addGold(gold - player.getGold());
        for (Goods kind : Goods.values()) {
            player.addGoods(kind, (goods == null ? 0 : goods[kind.ordinal()]) - player.getGoodsCount(kind));
        }
        updateLook(player.getNumber(), name, color);
        if (score != player.getScore()) {
            player.addPoints(score - player.getScore(), TerrainType.FIELDS); // the score by terrain is only known at the end of the game
        }
        target.updateScore(player);
    }

    private void showTileSelection(Fields fields) {
        Player player = player(fields);
        int selectedIndex = fields.integer(0, GameSettings.MAXIMAL_TILES_ON_HAND - 1);
        int count = fields.integer(1, GameSettings.MAXIMAL_TILES_ON_HAND);
        if (selectedIndex >= count) {
            throw new ProtocolException("The selected tile is not in the hand.");
        }
        List<Tile> tiles = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            TileType type = fields.enumeration(TileType.class);
            TileRotation rotation = fields.enumeration(TileRotation.class);
            if (type == TileType.Null) {
                throw new ProtocolException("A tile of the null type cannot be in a hand.");
            }
            Tile tile = new Tile(type);
            tile.rotateTo(rotation);
            tiles.add(tile);
        }
        fields.finish();
        selection = List.copyOf(tiles);
        target.showTileSelection(player, selection, selectedIndex);
    }

    private void updateTileSelection(Fields fields) {
        int selectedIndex = fields.integer(0, GameSettings.MAXIMAL_TILES_ON_HAND - 1);
        TileRotation rotation = fields.enumeration(TileRotation.class);
        fields.finish();
        if (selectedIndex >= selection.size()) {
            throw new ProtocolException("There is no tile " + selectedIndex + " to select.");
        }
        selection.get(selectedIndex).rotateTo(rotation);
        target.updateTileSelection(selectedIndex);
    }

    private void showGameOver(Fields fields) {
        Round current = requireRound();
        int playerCount = fields.integer(2, GameSettings.MAXIMAL_PLAYERS);
        if (playerCount != current.getPlayerCount()) {
            throw new ProtocolException("The final scores are for " + playerCount + " players, the game has " + current.getPlayerCount() + ".");
        }
        Round finished = newRound(playerCount);
        for (int seat = 0; seat < playerCount; seat++) {
            for (TerrainType terrain : TerrainType.basicTerrain()) {
                finished.getPlayer(seat).addPoints(fields.integer(0, MAX_SCORE), terrain);
            }
        }
        if (fields.remaining() > 0) {
            for (int seat = 0; seat < playerCount; seat++) {
                finished.getPlayer(seat).addPoints(fields.integer(-MAX_SCORE, MAX_SCORE), TerrainType.OTHER);
            }
        }
        fields.finish();
        target.showGameOver(finished);
    }

    private void updateLook(int seat, String received, PlayerColor color) {
        String name = Admission.cleanName(received).isEmpty() ? "?" : Admission.cleanName(received);
        if (!name.equals(settings.getPlayerName(seat))) {
            settings.setPlayerName(name, seat);
        }
        if (!color.equals(settings.getPlayerColor(seat))) {
            settings.setPlayerColor(color, seat);
        }
    }

    private PlayerColor color(Fields fields) {
        return new PlayerColor(fields.integer(0, COLOR_LIMIT), fields.integer(0, COLOR_LIMIT), fields.integer(0, COLOR_LIMIT));
    }

    private Grid newGrid() {
        return new Grid(settings.getGridWidth(), settings.getGridHeight(), settings.isAllowingEnclaves());
    }

    private Round newRound(int playerCount) {
        return new Round(playerCount, new TileStack(settings.getTileDistribution(), 1, 0L), requireGrid(), settings);
    }

    private Grid requireGrid() {
        if (grid == null) {
            throw new ProtocolException("There is no grid yet.");
        }
        return grid;
    }

    private Round requireRound() {
        if (round == null) {
            throw new ProtocolException("There is no round yet.");
        }
        return round;
    }

    private GridSpot spot(Fields fields) {
        int x = fields.integer(0, MAX_GRID_SIZE - 1);
        int y = fields.integer(0, MAX_GRID_SIZE - 1);
        Grid current = requireGrid();
        if (x >= current.getWidth() || y >= current.getHeight()) {
            throw new ProtocolException("The spot (" + x + ", " + y + ") is not on the grid.");
        }
        return current.getSpot(x, y);
    }

    private Tile placedTile(Fields fields) {
        GridSpot spot = spot(fields);
        if (spot.isFree()) {
            throw new ProtocolException("There is no tile on (" + spot.getX() + ", " + spot.getY() + ").");
        }
        return spot.getTile();
    }

    private Player player(Fields fields) {
        Round current = requireRound();
        int seat = fields.integer(0, GameSettings.MAXIMAL_PLAYERS - 1);
        if (seat >= current.getPlayerCount()) {
            throw new ProtocolException("There is no seat " + seat + ".");
        }
        return current.getPlayer(seat);
    }
}
