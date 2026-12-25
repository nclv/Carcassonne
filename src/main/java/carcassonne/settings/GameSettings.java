package carcassonne.settings;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

import carcassonne.model.Player;
import carcassonne.model.ai.Difficulty;
import carcassonne.model.terrain.TerrainType;
import carcassonne.model.tile.Expansion;
import carcassonne.model.tile.TileDistribution;
import carcassonne.model.tile.TileType;
import carcassonne.util.Messages;
import carcassonne.util.MinkowskiDistance;

/**
 * Class for the management of the Carcassonne game settings.
 * @author Timur Saglam
 */
public class GameSettings {
    // THRESHOLD CONSTANTS:
    public static final int MAXIMAL_PLAYERS = 5;
    public static final int MAXIMAL_TILES_ON_HAND = 5;
    public static final int TILE_RESOLUTION = 500;
    public static final int MAXIMAL_MEEPLES = 7;
    public static final int MAXIMAL_AI_MOVE_DELAY_IN_MILLISECONDS = 1500;
    public static final int AI_MOVE_DELAY_STEP_IN_MILLISECONDS = 100;
    private static final int DEFAULT_AI_MOVE_DELAY_IN_MILLISECONDS = 400;

    // STRING CONSTANTS
    public static final String TILE_FILE_TYPE = ".jpg";
    public static final String TILE_FOLDER_PATH = "tiles/";
    private static final String EMPTY = "";
    private static final String MEEPLE_PATH = "meeple/meeple_";
    private static final String PNG = ".png";
    private static final String TEMPLATE = "_template";
    private static final String[] DEFAULT_NAMES = {Messages.get("player.name.0"), "Alice", "Bob", "Carol", "Dan"};

    // COLOR CONSTANTS:
    private static final PlayerColor[] DEFAULT_COLORS = {PlayerColorPreset.BLUE.getColor(), PlayerColorPreset.RED.getColor(),
            PlayerColorPreset.GREEN.getColor(), PlayerColorPreset.ORANGE.getColor(), PlayerColorPreset.PURPLE.getColor()};

    // COSMETIC:
    private final List<PlayerColor> colors;
    private final List<String> names;

    // GAME SETUP:
    private int gridWidth;
    private int gridHeight;
    private int numberOfPlayers;
    private int stackSizeMultiplier;
    private MinkowskiDistance distanceMeasure;
    private final TileDistribution tileDistribution;
    private final List<Boolean> playerTypes;
    private final List<Difficulty> difficulties;
    private int aiMoveDelay;
    private Long tileStackSeed;

    // GAME RULES:
    private boolean allowFortifying;
    private boolean allowEnclaves;
    private int tilesPerPlayer;
    private final Map<TerrainType, Boolean> meepleRules;
    private boolean splitPatternScore;
    private final Set<RuleOption> options = EnumSet.noneOf(RuleOption.class);

    // OTHER/INTERNAL
    private boolean gridSizeChanged;
    private final List<SettingsListener> changeListeners;

    /**
     * Creates a settings instance. Instances hold different setting values when one is changed.
     */
    public GameSettings() {
        colors = new ArrayList<>(Arrays.asList(DEFAULT_COLORS));
        names = new ArrayList<>(Arrays.asList(DEFAULT_NAMES));
        playerTypes = new ArrayList<>(Arrays.asList(false, true, true, true, true));
        difficulties = new ArrayList<>(Collections.nCopies(MAXIMAL_PLAYERS, Difficulty.MODERATE));
        meepleRules = new EnumMap<>(TerrainType.class);
        TerrainType.basicTerrain().forEach(it -> meepleRules.put(it, true));
        tileDistribution = new TileDistribution();
        setDistanceMeasure(MinkowskiDistance.ROUNDED_SQUARE);
        numberOfPlayers = 2;
        tilesPerPlayer = 1;
        stackSizeMultiplier = 1;
        gridWidth = 45;
        gridHeight = 27;
        allowEnclaves = true;
        aiMoveDelay = DEFAULT_AI_MOVE_DELAY_IN_MILLISECONDS;
        changeListeners = new CopyOnWriteArrayList<>();
    }

    /**
     * Getter for the AI move delay, the minimal duration of a move of a computer-controlled player.
     * @return the AI move delay in milliseconds.
     */
    public int getAIMoveDelay() {
        return aiMoveDelay;
    }

    /**
     * Returns the difficulty level of a player with a certain number, which applies if the player is computer-controlled.
     * @param playerNumber is the number of the player.
     * @return the difficulty level.
     */
    public Difficulty getDifficulty(int playerNumber) {
        return difficulties.get(playerNumber);
    }

    /**
     * Returns the distance measure used for AI players.
     * @return the specific Minkowski distance.
     */
    public MinkowskiDistance getDistanceMeasure() {
        return distanceMeasure;
    }

    /**
     * Getter for the height of the grid.
     * @return the gridHeight the grid height in tiles.
     */
    public int getGridHeight() {
        return gridHeight;
    }

    /**
     * Getter for the width of the grid.
     * @return the gridWidth the grid width in tiles.
     */
    public int getGridWidth() {
        return gridWidth;
    }

    /**
     * Returns for a specific meeple type if meeple placement is enabled or disabled.
     * @param type it the specific meeple type to query.
     * @return true if placement is enabled.
     */
    public boolean getMeepleRule(TerrainType type) {
        return meepleRules.getOrDefault(type, false);
    }

    /**
     * Returns how many player are playing in the next round.
     * @return the amount of players.
     */
    public int getNumberOfPlayers() {
        return numberOfPlayers;
    }

    /**
     * Returns the {@link PlayerColor} of a specific {@link Player}.
     * @param playerNumber is the number of the {@link Player}.
     * @return the {@link PlayerColor}.
     */
    public PlayerColor getPlayerColor(int playerNumber) {
        return colors.get(playerNumber);
    }

    /**
     * Returns the name of a specific {@link Player}.
     * @param playerNumber is the number of the {@link Player}.
     * @return the name.
     */
    public String getPlayerName(int playerNumber) {
        return names.get(playerNumber);
    }

    /**
     * Returns the value for the split points option.
     * @return true if points of a pattern should be split instead of every player getting the score.
     */
    public boolean getSplitPatternScore() {
        return splitPatternScore;
    }

    /**
     * Returns the multiplier for the tile amounts in a tile stack. When a tile amount is 2 and the stack multiplier is 2
     * the tile stack contains for tiles of this type.
     * @return the stack size multiplier.
     */
    public int getStackSizeMultiplier() {
        return stackSizeMultiplier;
    }

    /**
     * Returns the seed for the tile order and rotations of the tile stacks of new rounds.
     * @return the seed, or empty if every tile stack is random, which is the default.
     */
    public Optional<Long> getTileStackSeed() {
        return Optional.ofNullable(tileStackSeed);
    }

    /**
     * Getter for the current tile distribution.
     * @return the tile distribution.
     */
    public TileDistribution getTileDistribution() {
        return tileDistribution;
    }

    /**
     * Specifies the tiles that each player can hold on his hand.
     * @return the tiles per player.
     */
    public int getTilesPerPlayer() {
        return tilesPerPlayer;
    }

    /**
     * @return determines whether it is legal to enclose free spot with tiles, leading to the free spots forming enclaves.
     */
    public boolean isAllowingEnclaves() {
        return allowEnclaves;
    }

    /**
     * Checks whether every player has the large meeple, which is part of the Inns and Cathedrals expansion.
     * @return true if the tile distribution contains the expansion.
     */
    public boolean isLargeMeepleEnabled() {
        return Expansion.INNS_AND_CATHEDRALS.isIncludedIn(tileDistribution::getQuantity);
    }

    /**
     * Checks whether every player has the abbey tile, the mayor and the wagon, which are part of the Abbey and Mayor
     * expansion. The quantity of the abbey in the tile distribution switches them on.
     * @return true if the tile distribution contains the abbey.
     */
    public boolean isAbbeyAndMayorEnabled() {
        return tileDistribution.getQuantity(TileType.Abbey) > 0;
    }

    /**
     * Checks whether every player has the builder and the pig, which are part of the Traders and Builders expansion.
     * @return true if the tile distribution contains the expansion.
     */
    public boolean isTradersAndBuildersEnabled() {
        return Expansion.TRADERS_AND_BUILDERS.isIncludedIn(tileDistribution::getQuantity);
    }

    /**
     * Checks whether gold ingots are part of the game, which belong to the Gold Mines expansion.
     * @return true if the tile distribution contains the expansion.
     */
    public boolean isGoldMinesEnabled() {
        return Expansion.GOLD_MINES.isIncludedIn(tileDistribution::getQuantity);
    }

    /**
     * Checks whether tower floors and prisoners are part of the game, which belong to The Tower.
     * @return true if the tile distribution contains the expansion.
     */
    public boolean isTowerEnabled() {
        return Expansion.TOWER.isIncludedIn(tileDistribution::getQuantity);
    }

    /**
     * Determines if the King and Robber tokens are in the game.
     * @return true if they are.
     */
    public boolean isKingAndRobber() {
        return isEnabled(RuleOption.KING_AND_ROBBER);
    }

    /**
     * Changes whether the King and Robber tokens are in the game.
     * @param kingAndRobber is true to play with the tokens.
     */
    public void setKingAndRobber(boolean kingAndRobber) {
        setEnabled(RuleOption.KING_AND_ROBBER, kingAndRobber);
    }

    /**
     * Checks whether a rule option is switched on.
     * @param option is the option.
     * @return true if it is on.
     */
    public boolean isEnabled(RuleOption option) {
        return options.contains(option);
    }

    /**
     * Switches a rule option on or off.
     * @param option is the option.
     * @param enabled is true to switch it on.
     */
    public void setEnabled(RuleOption option, boolean enabled) {
        if (enabled) {
            options.add(option);
        } else {
            options.remove(option);
        }
    }

    /**
     * Returns the rule options that are switched on.
     * @return a copy of the set of options.
     */
    public Set<RuleOption> getOptions() {
        return EnumSet.copyOf(options);
    }

    /**
     * Switches exactly the given rule options on.
     * @param newOptions are the options that are on afterwards.
     */
    public void setOptions(Set<RuleOption> newOptions) {
        options.clear();
        options.addAll(newOptions);
    }

    /**
     * Determines if players are allowed to directly place meeples on patterns they already own.
     * @return true if it is allowed.
     */
    public boolean isAllowingFortifying() {
        return allowFortifying;
    }

    /**
     * Gives information whether the user or the game changed the grid size settings.
     * @return the true if the size was changed.
     */
    public boolean isGridSizeChanged() {
        return gridSizeChanged;
    }

    /**
     * Checks if a player with a certain number is set to be computer-controlled.
     * @param playerNumber is the number of the player.
     * @return true if he is computer-controlled.
     */
    public boolean isPlayerComputerControlled(int playerNumber) {
        return playerTypes.get(playerNumber);
    }

    /**
     * Registers a listener for changes of player names and colors.
     * @param listener is called on the thread that changes the settings.
     */
    public void addListener(SettingsListener listener) {
        changeListeners.add(listener);
    }

    /**
     * Sets the AI move delay, the minimal duration of a move of a computer-controlled player.
     * @param delayInMilliseconds is the new AI move delay in milliseconds.
     */
    public void setAIMoveDelay(int delayInMilliseconds) {
        aiMoveDelay = delayInMilliseconds;
    }

    /**
     * Determines whether it is legal to enclose free spot with tiles, leading to the free spots forming enclaves.
     * @param allowEnclaves set to true if enclaves are allowed.
     */
    public void setAllowEnclaves(boolean allowEnclaves) {
        this.allowEnclaves = allowEnclaves;
    }

    /**
     * Changes whether players are allowed to directly place meeples on patterns they already own.
     * @param allowFortifying forbids or allows fortifying.
     */
    public void setAllowFortifying(boolean allowFortifying) {
        this.allowFortifying = allowFortifying;
    }

    /**
     * Sets the difficulty level of a player with a certain number, which applies if the player is computer-controlled.
     * @param difficulty is the difficulty level to set.
     * @param playerNumber is the number of the player.
     */
    public void setDifficulty(Difficulty difficulty, int playerNumber) {
        difficulties.set(playerNumber, difficulty);
    }

    /**
     * Sets the distance measure used for AI players.
     * @param distanceMeasure is the specific Minkowski distance to set.
     */
    public void setDistanceMeasure(MinkowskiDistance distanceMeasure) {
        this.distanceMeasure = distanceMeasure;
    }

    /**
     * Setter for the height of grid.
     * @param gridHeight the grid height in tiles.
     */
    public void setGridHeight(int gridHeight) {
        this.gridHeight = gridHeight;
        gridSizeChanged = true;
    }

    /**
     * Sets the indicator of grid size change.
     * @param gridSizeChanged the value to set the indicator to.
     */
    public void setGridSizeChanged(boolean gridSizeChanged) {
        this.gridSizeChanged = gridSizeChanged;
    }

    /**
     * Setter for the width of grid.
     * @param gridWidth the grid width in tiles.
     */
    public void setGridWidth(int gridWidth) {
        this.gridWidth = gridWidth;
        gridSizeChanged = true;
    }

    /**
     * Specifies how many player are playing in the next round.
     * @param numberOfPlayers is the amount of players.
     */
    public void setNumberOfPlayers(int numberOfPlayers) {
        this.numberOfPlayers = numberOfPlayers;
    }

    /**
     * Changes the {@link PlayerColor} of a specific {@link Player}.
     * @param color is the new color.
     * @param playerNumber is the number of the {@link Player}.
     */
    public void setPlayerColor(PlayerColor color, int playerNumber) {
        colors.set(playerNumber, color);
        notifyListeners();
    }

    /**
     * Sets a player with a certain number to be computer-controlled or not.
     * @param computerControlled determines whether he is computer-controlled.
     * @param playerNumber is the number of the player.F
     */
    public void setPlayerComputerControlled(boolean computerControlled, int playerNumber) {
        playerTypes.set(playerNumber, computerControlled);
    }

    /**
     * Changes the name of a specific {@link Player}.
     * @param name is the new name.
     * @param playerNumber is the number of the {@link Player}.
     */
    public void setPlayerName(String name, int playerNumber) {
        names.set(playerNumber, name);
        notifyListeners();
    }

    /**
     * Sets the value for the split points option.
     * @param splitPatternScore determines if points of a pattern should be split instead of every player getting the score.
     */
    public void setSplitPatternScore(boolean splitPatternScore) {
        this.splitPatternScore = splitPatternScore;
    }

    /**
     * Sets the multiplier for the tile amounts in a tile stack. When a tile amount is 2 and the stack multiplier is 2 the
     * tile stack contains for tiles of this type.
     * @param stackSizeMultiplier is the new stack size multiplier.
     */
    public void setStackSizeMultiplier(int stackSizeMultiplier) {
        this.stackSizeMultiplier = stackSizeMultiplier;
    }

    /**
     * Sets the seed for the tile order and rotations of the tile stacks of new rounds. Rounds with the same seed and the
     * same tile distribution get the same tile stack.
     * @param tileStackSeed is the seed, or null to make every tile stack random.
     */
    public void setTileStackSeed(Long tileStackSeed) {
        this.tileStackSeed = tileStackSeed;
    }

    /**
     * Changes how many tiles each player can hold on his hand.
     * @param tilesPerPlayer is the new amount of tiles per player.
     */
    public void setTilesPerPlayer(int tilesPerPlayer) {
        this.tilesPerPlayer = tilesPerPlayer;
    }

    /**
     * Toggles whether for a specific meeple type if meeple placement is enabled or disabled.
     * @param type it the specific meeple type.
     */
    public void toggleMeepleRule(TerrainType type) {
        meepleRules.computeIfPresent(type, (_, enabled) -> !enabled);
    }

    private void notifyListeners() {
        for (SettingsListener listener : changeListeners) {
            listener.settingsChanged();
        }
    }

    /**
     * Builds the path to the image of a specific meeple type.
     * @param type is the type of terrain the meeple occupies.
     * @param isTemplate specifies whether the template image should be loaded.
     * @return the path as a String.
     */
    public static String getMeeplePath(TerrainType type, boolean isTemplate) { // TODO (MEDIUM) [UTILS] move to image loading utility class?
        TerrainType meepleTerrain = type == TerrainType.RIVER ? TerrainType.OTHER : type; // nothing can be placed on a river
        return MEEPLE_PATH + meepleTerrain.toString().toLowerCase(Locale.UK) + (isTemplate ? TEMPLATE : EMPTY) + PNG;
    }
}