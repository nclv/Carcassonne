package carcassonne.control.replay;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import carcassonne.model.MeepleKind;
import carcassonne.model.Tower;
import carcassonne.model.grid.GridDirection;
import carcassonne.model.grid.WagonTarget;
import carcassonne.model.terrain.TerrainType;
import carcassonne.model.tile.TileRotation;
import carcassonne.model.tile.TileType;
import carcassonne.settings.GameSettings;
import carcassonne.settings.RuleOption;

/**
 * Everything needed to play a game again: the settings that matter for the rules, the seed of the tile stack and the
 * decisions of the players in order. A finished game also contains the final scores. The record has a small text
 * format, see {@link #toText()} and {@link #parse(String)}.
 * @param playerCount is the number of players.
 * @param gridWidth is the width of the grid.
 * @param gridHeight is the height of the grid.
 * @param tilesPerPlayer is the number of tiles in each hand.
 * @param stackSizeMultiplier is the multiplier for the amounts of the tile distribution.
 * @param tileStackSeed is the seed of the tile stack, which determines the order and rotation of the tiles.
 * @param allowEnclaves is the enclave rule.
 * @param allowFortifying is the fortifying rule.
 * @param splitPatternScore is the rule that splits the points of a pattern between its owners.
 * @param options are the rule options that are switched on, such as the King and Robber tokens.
 * @param meepleRules tells for each basic terrain whether meeples can be placed on it.
 * @param tileQuantities are the tile amounts that differ from the default distribution.
 * @param decisions are the moves and the dropped tiles in the order they were made.
 * @param scores are the final scores of the players, empty if the game was not finished.
 * @param aborted is true if the game was aborted instead of finished.
 */
public record GameRecord(int playerCount, int gridWidth, int gridHeight, int tilesPerPlayer, int stackSizeMultiplier, long tileStackSeed,
        boolean allowEnclaves, boolean allowFortifying, boolean splitPatternScore, Set<RuleOption> options, Map<TerrainType, Boolean> meepleRules,
        Map<TileType, Integer> tileQuantities, List<Decision> decisions, List<Integer> scores, boolean aborted) {

    /**
     * The first line of the text format, which includes the version of the format.
     */
    public static final String FILE_HEADER = "carcassonne-replay 2";
    private static final String FIRST_FILE_HEADER = "carcassonne-replay 1"; // its skipped tiles go under the stack and the turn passes
    private static final String NO_MEEPLE = "-";

    /**
     * Creates the record of the decisions and the result.
     */
    public GameRecord {
        options = Set.copyOf(options);
        meepleRules = Map.copyOf(meepleRules);
        tileQuantities = Map.copyOf(tileQuantities);
        decisions = List.copyOf(decisions);
        scores = List.copyOf(scores);
    }

    /**
     * A decision of a player in a turn.
     */
    public sealed interface Decision permits Move, Drop, Wagon, Gold, TowerFloor, TowerMeeple, BuyBack {

        /**
         * Returns the line of the text format.
         * @return the line without line break.
         */
        String toLine();
    }

    /**
     * A tile placement with an optional meeple on that tile.
     * @param tile is the type of the placed tile.
     * @param rotation is the rotation of the tile, limited to the distinct rotations of its type.
     * @param x is the x coordinate of the placement.
     * @param y is the y coordinate of the placement.
     * @param meeple is the position of the meeple on the tile, or null if no meeple was placed.
     * @param kind is the kind of the meeple.
     * @param companion is the builder or pig next to the meeple, or null for none.
     */
    public record Move(TileType tile, TileRotation rotation, int x, int y, GridDirection meeple, MeepleKind kind, MeepleKind companion)
            implements Decision {

        /**
         * Creates a move with a meeple of any kind and no builder or pig.
         * @param tile is the type of the placed tile.
         * @param rotation is the rotation of the tile.
         * @param x is the x coordinate of the placement.
         * @param y is the y coordinate of the placement.
         * @param meeple is the position of the meeple on the tile, or null if no meeple was placed.
         * @param kind is the kind of the meeple.
         */
        public Move(TileType tile, TileRotation rotation, int x, int y, GridDirection meeple, MeepleKind kind) {
            this(tile, rotation, x, y, meeple, kind, null);
        }

        /**
         * Creates a move with a standard or the large meeple.
         * @param tile is the type of the placed tile.
         * @param rotation is the rotation of the tile.
         * @param x is the x coordinate of the placement.
         * @param y is the y coordinate of the placement.
         * @param meeple is the position of the meeple on the tile, or null if no meeple was placed.
         * @param large is true if the meeple is the large meeple.
         */
        public Move(TileType tile, TileRotation rotation, int x, int y, GridDirection meeple, boolean large) {
            this(tile, rotation, x, y, meeple, large ? MeepleKind.LARGE : MeepleKind.STANDARD);
        }

        /**
         * Checks whether the meeple is the large meeple.
         * @return true if it is.
         */
        public boolean large() {
            return kind == MeepleKind.LARGE;
        }

        @Override
        public String toLine() {
            boolean showKind = kind != MeepleKind.STANDARD || companion != null;
            return "move %s %s %d %d %s%s%s".formatted(tile, rotation, x, y, meeple == null ? NO_MEEPLE : meeple,
                    showKind ? " " + kind.name().toLowerCase(Locale.ROOT) : "",
                    companion == null ? "" : " +" + companion.name().toLowerCase(Locale.ROOT));
        }
    }

    /**
     * A turn in which the player skipped the tile placement and put a tile back under the stack.
     * @param tile is the type of the dropped tile.
     */
    public record Drop(TileType tile) implements Decision {

        @Override
        public String toLine() {
            return "drop " + tile;
        }
    }

    /**
     * The choice of a player what to do with a wagon after its feature was scored, which follows the move of the turn.
     * @param target is the feature the wagon moved to, or null if the player left the wagon unplaced.
     */
    public record Wagon(WagonTarget target) implements Decision {

        @Override
        public String toLine() {
            return target == null ? "wagon " + NO_MEEPLE : "wagon %d %d %s".formatted(target.x(), target.y(), target.position());
        }
    }

    /**
     * The tile that got the second gold ingot after a tile with a gold symbol was placed, which follows the move of the
     * turn.
     * @param x is the x coordinate of the tile.
     * @param y is the y coordinate of the tile.
     */
    public record Gold(int x, int y) implements Decision {

        @Override
        public String toLine() {
            return "gold %d %d".formatted(x, y);
        }
    }

    /**
     * A floor that the player built on a tower instead of placing a meeple, with the meeple that it captured, which follows
     * the move of the turn.
     * @param x is the x coordinate of the tile with the tower.
     * @param y is the y coordinate of the tile with the tower.
     * @param capture is the captured meeple, or null if none was captured.
     */
    public record TowerFloor(int x, int y, Tower.Capture capture) implements Decision {

        @Override
        public String toLine() {
            if (capture == null) {
                return "floor %d %d %s".formatted(x, y, NO_MEEPLE);
            }
            return "floor %d %d %d %d %s".formatted(x, y, capture.x(), capture.y(), capture.onTower() ? "tower" : "feature");
        }
    }

    /**
     * A meeple that the player put on a tower instead of a feature, which follows the move of the turn.
     * @param x is the x coordinate of the tile with the tower.
     * @param y is the y coordinate of the tile with the tower.
     * @param kind is the kind of the meeple.
     */
    public record TowerMeeple(int x, int y, MeepleKind kind) implements Decision {

        @Override
        public String toLine() {
            return "towermeeple %d %d %s".formatted(x, y, kind);
        }
    }

    /**
     * A captured meeple that the active player bought back, which is recorded when it happens and is replayed at the start
     * of the turn.
     * @param jailer is the number of the player who held the meeple.
     * @param kind is the kind of the meeple.
     */
    public record BuyBack(int jailer, MeepleKind kind) implements Decision {

        @Override
        public String toLine() {
            return "buyback %d %s".formatted(jailer, kind);
        }
    }

    /**
     * Creates the record of a game that just started, without decisions.
     * @param settings are the settings of the game.
     * @param playerCount is the number of players.
     * @param seed is the seed of the tile stack.
     * @return the record.
     */
    public static GameRecord start(GameSettings settings, int playerCount, long seed) {
        Map<TerrainType, Boolean> meepleRules = new EnumMap<>(TerrainType.class);
        TerrainType.basicTerrain().forEach(it -> meepleRules.put(it, settings.getMeepleRule(it)));
        Map<TileType, Integer> tileQuantities = new EnumMap<>(TileType.class);
        for (TileType type : TileType.validTiles()) {
            int quantity = settings.getTileDistribution().getQuantity(type);
            if (quantity != type.getAmount()) {
                tileQuantities.put(type, quantity);
            }
        }
        return new GameRecord(playerCount, settings.getGridWidth(), settings.getGridHeight(), settings.getTilesPerPlayer(),
                settings.getStackSizeMultiplier(), seed, settings.isAllowingEnclaves(), settings.isAllowingFortifying(),
                settings.getSplitPatternScore(), settings.getOptions(), meepleRules, tileQuantities, List.of(), List.of(), false);
    }

    /**
     * Returns a copy with other decisions.
     * @param newDecisions are the decisions of the copy.
     * @return the copy.
     */
    public GameRecord withDecisions(List<Decision> newDecisions) {
        return new GameRecord(playerCount, gridWidth, gridHeight, tilesPerPlayer, stackSizeMultiplier, tileStackSeed, allowEnclaves, allowFortifying,
                splitPatternScore, options, meepleRules, tileQuantities, newDecisions, scores, aborted);
    }

    /**
     * Returns a copy with another result.
     * @param newScores are the final scores, empty if the game is not finished.
     * @param wasAborted tells whether the game was aborted.
     * @return the copy.
     */
    public GameRecord withResult(List<Integer> newScores, boolean wasAborted) {
        return new GameRecord(playerCount, gridWidth, gridHeight, tilesPerPlayer, stackSizeMultiplier, tileStackSeed, allowEnclaves, allowFortifying,
                splitPatternScore, options, meepleRules, tileQuantities, decisions, newScores, wasAborted);
    }

    /**
     * Writes the record in the text format: the header line, the settings, one line per decision and the result. Lines
     * starting with <code>#</code> are comments for people and ignored when reading.
     * @return the text with line feeds as line breaks.
     */
    public String toText() {
        StringBuilder text = new StringBuilder(FILE_HEADER).append('\n');
        text.append("players ").append(playerCount).append('\n');
        text.append("grid ").append(gridWidth).append(' ').append(gridHeight).append('\n');
        text.append("hand ").append(tilesPerPlayer).append('\n');
        text.append("stack ").append(stackSizeMultiplier).append(' ').append(tileStackSeed).append('\n');
        text.append("rules enclaves=").append(allowEnclaves).append(" fortifying=").append(allowFortifying).append(" split=")
                .append(splitPatternScore);
        if (!options.isEmpty()) {
            text.append(" options=").append(options.stream().sorted().map(Enum::name).collect(Collectors.joining(",")));
        }
        text.append('\n');
        text.append("meeples");
        for (TerrainType type : TerrainType.basicTerrain()) {
            text.append(' ').append(type).append('=').append(meepleRules.get(type));
        }
        text.append('\n');
        if (!tileQuantities.isEmpty()) {
            text.append("distribution");
            for (TileType type : TileType.values()) {
                if (tileQuantities.containsKey(type)) {
                    text.append(' ').append(type).append('=').append(tileQuantities.get(type));
                }
            }
            text.append('\n');
        }
        decisions.forEach(it -> text.append(it.toLine()).append('\n'));
        if (!scores.isEmpty()) {
            text.append("result");
            scores.forEach(it -> text.append(' ').append(it));
            text.append('\n');
        }
        if (aborted) {
            text.append("aborted\n");
        }
        return text.toString();
    }

    /**
     * Reads a record from the text format.
     * @param text is the text.
     * @return the record.
     * @throws IllegalArgumentException if the text is not a valid record.
     */
    public static GameRecord parse(String text) {
        List<String> lines = text.lines().map(String::strip).filter(it -> !it.isEmpty() && !it.startsWith("#")).toList();
        if (lines.isEmpty() || !lines.getFirst().equals(FILE_HEADER) && !lines.getFirst().equals(FIRST_FILE_HEADER)) {
            throw new IllegalArgumentException("Not a replay: the first line must be '" + FILE_HEADER + "'.");
        }
        boolean firstFormat = lines.getFirst().equals(FIRST_FILE_HEADER);
        Map<String, String[]> fields = new HashMap<>();
        List<Decision> decisions = new ArrayList<>();
        List<Integer> scores = List.of();
        boolean aborted = false;
        for (String line : lines.subList(1, lines.size())) {
            String[] parts = line.split("\\s+");
            try {
                switch (parts[0]) {
                    case "move" -> decisions.add(parseMove(parts));
                    case "drop" -> decisions.add(new Drop(TileType.valueOf(parts[1])));
                    case "wagon" -> decisions.add(parseWagon(parts));
                    case "gold" -> decisions.add(new Gold(Integer.parseInt(parts[1]), Integer.parseInt(parts[2])));
                    case "floor" -> decisions.add(parseFloor(parts));
                    case "towermeeple" -> decisions
                            .add(new TowerMeeple(Integer.parseInt(parts[1]), Integer.parseInt(parts[2]), MeepleKind.valueOf(parts[3])));
                    case "buyback" -> decisions.add(new BuyBack(Integer.parseInt(parts[1]), MeepleKind.valueOf(parts[2])));
                    case "result" -> scores = Arrays.stream(parts).skip(1).map(Integer::valueOf).toList();
                    case "aborted" -> aborted = true;
                    default -> fields.put(parts[0], parts);
                }
            } catch (RuntimeException exception) {
                throw new IllegalArgumentException("Invalid replay line: " + line, exception);
            }
        }
        try {
            Map<String, String> rules = keyValues(required(fields, "rules"));
            Map<TerrainType, Boolean> meepleRules = new EnumMap<>(TerrainType.class);
            keyValues(required(fields, "meeples")).forEach((key, value) -> meepleRules.put(TerrainType.valueOf(key), Boolean.valueOf(value)));
            Map<TileType, Integer> tileQuantities = new EnumMap<>(TileType.class);
            if (fields.containsKey("distribution")) {
                keyValues(fields.get("distribution")).forEach((key, value) -> tileQuantities.put(TileType.valueOf(key), Integer.valueOf(value)));
            }
            String[] grid = required(fields, "grid");
            String[] stack = required(fields, "stack");
            Set<RuleOption> options = parseOptions(rules.get("options"));
            if (firstFormat) {
                options.add(RuleOption.LEGACY_TILE_DROPPING);
            }
            return new GameRecord(Integer.parseInt(required(fields, "players")[1]), Integer.parseInt(grid[1]), Integer.parseInt(grid[2]),
                    Integer.parseInt(required(fields, "hand")[1]), Integer.parseInt(stack[1]), Long.parseLong(stack[2]),
                    Boolean.parseBoolean(rules.get("enclaves")), Boolean.parseBoolean(rules.get("fortifying")),
                    Boolean.parseBoolean(rules.get("split")), options, meepleRules, tileQuantities, decisions, scores, aborted);
        } catch (RuntimeException exception) {
            throw new IllegalArgumentException("Invalid replay settings: " + exception.getMessage(), exception);
        }
    }

    private static TowerFloor parseFloor(String[] parts) {
        int x = Integer.parseInt(parts[1]);
        int y = Integer.parseInt(parts[2]);
        if (parts[3].equals(NO_MEEPLE)) {
            return new TowerFloor(x, y, null);
        }
        return new TowerFloor(x, y, new Tower.Capture(Integer.parseInt(parts[3]), Integer.parseInt(parts[4]), parts[5].equals("tower")));
    }

    private static Set<RuleOption> parseOptions(String text) {
        Set<RuleOption> options = EnumSet.noneOf(RuleOption.class);
        if (text != null) {
            Arrays.stream(text.split(",")).map(RuleOption::valueOf).forEach(options::add);
        }
        return options;
    }

    private static Move parseMove(String[] parts) {
        GridDirection meeple = NO_MEEPLE.equals(parts[5]) ? null : GridDirection.valueOf(parts[5]);
        MeepleKind kind = MeepleKind.STANDARD;
        MeepleKind companion = null;
        for (int i = 6; i < parts.length; i++) {
            if (parts[i].startsWith("+")) {
                companion = MeepleKind.valueOf(parts[i].substring(1).toUpperCase(Locale.ROOT));
            } else {
                kind = MeepleKind.valueOf(parts[i].toUpperCase(Locale.ROOT));
            }
        }
        return new Move(TileType.valueOf(parts[1]), TileRotation.valueOf(parts[2]), Integer.parseInt(parts[3]), Integer.parseInt(parts[4]), meeple,
                kind, companion);
    }

    private static Wagon parseWagon(String[] parts) {
        if (NO_MEEPLE.equals(parts[1])) {
            return new Wagon(null);
        }
        return new Wagon(new WagonTarget(Integer.parseInt(parts[1]), Integer.parseInt(parts[2]), GridDirection.valueOf(parts[3])));
    }

    private static String[] required(Map<String, String[]> fields, String key) {
        String[] parts = fields.get(key);
        if (parts == null) {
            throw new IllegalArgumentException("missing line '" + key + "'");
        }
        return parts;
    }

    private static Map<String, String> keyValues(String[] parts) {
        Map<String, String> values = new LinkedHashMap<>();
        for (int i = 1; i < parts.length; i++) {
            String[] pair = parts[i].split("=", 2);
            values.put(pair[0], pair[1]);
        }
        return values;
    }
}
