package carcassonne.model;

import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import carcassonne.model.terrain.TerrainType;
import carcassonne.model.tile.Tile;
import carcassonne.model.tile.TileType;
import carcassonne.settings.GameSettings;
import carcassonne.settings.PlayerColor;

/**
 * The class for the player objects. It manages the meeples and the score.
 * @author Timur Saglam
 */
public class Player {
    private final int maximalTiles;
    private int freeMeeples;
    private final int number;
    private int overallScore;
    private Map<TerrainType, Integer> terrainSpecificScores;
    private final GameSettings settings;
    private final List<Tile> handOfTiles;
    private volatile boolean computerControlled;
    private final List<Meeple> placedMeeples;
    private final Set<MeepleKind> freeSpecialMeeples = EnumSet.noneOf(MeepleKind.class);
    private Tile abbey;
    private volatile MeepleKind onlyKind;
    private final Map<Goods, Integer> goods = new EnumMap<>(Goods.class);
    private int gold;
    private int towerFloors;
    private boolean towerGame;
    private final List<Prisoner> prisoners = new ArrayList<>();
    private Meeple builderAside;
    private volatile boolean king;
    private volatile boolean robber;

    /**
     * Simple constructor.
     * @param number is the number of the player.
     * @param settings are the {@link GameSettings}.
     */
    public Player(int number, GameSettings settings) {
        this.number = number;
        this.settings = settings;
        freeMeeples = GameSettings.MAXIMAL_MEEPLES;
        maximalTiles = settings.getTilesPerPlayer();
        handOfTiles = new ArrayList<>();
        placedMeeples = new ArrayList<>();
        if (settings.isLargeMeepleEnabled()) {
            freeSpecialMeeples.add(MeepleKind.LARGE);
        }
        if (settings.isAbbeyAndMayorEnabled()) {
            freeSpecialMeeples.add(MeepleKind.MAYOR);
            freeSpecialMeeples.add(MeepleKind.BARN);
            freeSpecialMeeples.add(MeepleKind.WAGON);
            abbey = new Tile(TileType.Abbey);
        }
        if (settings.isTradersAndBuildersEnabled()) {
            freeSpecialMeeples.add(MeepleKind.BUILDER);
            freeSpecialMeeples.add(MeepleKind.PIG);
        }
        if (settings.isTowerEnabled()) {
            towerFloors = Tower.floorsPerPlayer(settings.getNumberOfPlayers()); // a round sets the floors for its players
            towerGame = true;
        }
        computerControlled = settings.isPlayerComputerControlled(number);
        initializeScores();
    }

    /**
     * Returns the number of tower floors the player has left.
     * @return the number of floors.
     */
    public int getTowerFloors() {
        return towerFloors;
    }

    /**
     * Takes a tower floor from the supply of the player to build a tower.
     */
    public void takeTowerFloor() {
        if (towerFloors <= 0) {
            throw new IllegalStateException("No tower floor is left.");
        }
        towerFloors--;
    }

    /**
     * Sets the number of tower floors, for mirrors of a game whose host has counted them.
     * @param count is the number of floors.
     */
    public void setTowerFloors(int count) {
        towerFloors = count;
        towerGame = true;
    }

    /**
     * Tells whether the game has towers, so a view shows the floors and the prisoners.
     * @return true if the game has The Tower, or a host told a mirror about the floors.
     */
    public boolean isTowerGame() {
        return towerGame;
    }

    /**
     * Returns the meeples of other players or of this player that this player holds as prisoners.
     * @return a copy of the list, in the order they were captured.
     */
    public List<Prisoner> getPrisoners() {
        return new ArrayList<>(prisoners);
    }

    /**
     * Takes a captured meeple as a prisoner.
     * @param prisoner is the meeple.
     */
    public void addPrisoner(Prisoner prisoner) {
        prisoners.add(prisoner);
    }

    /**
     * Lets a prisoner go back to its owner's supply.
     * @param prisoner is the prisoner, which this player holds.
     */
    public void releasePrisoner(Prisoner prisoner) {
        if (!prisoners.remove(prisoner)) {
            throw new IllegalStateException("Player " + number + " holds no " + prisoner);
        }
        prisoner.owner().giveBack(prisoner.kind());
    }

    /**
     * Removes a meeple from the placed meeples of the player without giving it back to the supply.
     * @param meeple is the meeple that a tower captured.
     */
    void dropFromBoard(Meeple meeple) {
        placedMeeples.remove(meeple);
    }

    // a meeple that was a prisoner is in the supply again
    private void giveBack(MeepleKind kind) {
        if (kind == MeepleKind.STANDARD) {
            freeMeeples++;
        } else {
            freeSpecialMeeples.add(kind);
        }
    }

    /**
     * Takes a meeple out of the supply because another player holds it as a prisoner, for a mirror of a game that is going
     * on.
     * @param kind is the kind of the meeple.
     */
    public void giveUpToCaptivity(MeepleKind kind) {
        if (kind == MeepleKind.STANDARD) {
            freeMeeples--;
        } else {
            freeSpecialMeeples.remove(kind);
        }
    }

    /**
     * Adds points to the players score value and keeps track of the type of score.
     * @param amount is the amount of points the player gets.
     * @param scoreType is the pattern type responsible for the points.
     */
    public void addPoints(int amount, TerrainType scoreType) {
        terrainSpecificScores.put(scoreType, terrainSpecificScores.get(scoreType) + amount);
        overallScore += amount;
    }

    /**
     * Adds a tile to the hand of the player if there is space.
     * @param tile the new tile.
     * @return true if successfully added, false if the hand is full.
     */
    public boolean addTile(Tile tile) {
        if (handOfTiles.size() < maximalTiles) {
            return handOfTiles.add(tile);
        }
        return false;
    }

    /**
     * Drops a tile from the hand of the player.
     * @param tile is the tile to drop.
     * @return true if it was dropped, false if it is not in the hand of the player.
     */
    public boolean dropTile(Tile tile) {
        if (tile == abbey && abbey != null) {
            abbey = null;
            return true;
        }
        return handOfTiles.remove(tile);
    }

    /**
     * Returns the meeples of the player that stand on the grid, in the order they were placed. The builder and the pig that
     * stand next to them are not part of the list.
     * @return a copy of the list.
     */
    public List<Meeple> getPlacedMeeples() {
        return placedMeeples.stream().filter(Meeple::isPlaced).toList();
    }

    /**
     * Puts the builder next to the tile stacks, where it waits for the second turn it grants.
     * @param builder is the builder, which was taken from its meeple.
     */
    public void setBuilderAside(Meeple builder) {
        builderAside = builder;
    }

    /**
     * Takes the builder from next to the tile stacks back into the supply.
     * @return true if the builder was there, which means the player has a second turn.
     */
    public boolean takeBuilderBack() {
        if (builderAside == null) {
            return false;
        }
        returnMeeple(builderAside);
        builderAside = null;
        return true;
    }

    /**
     * Adds goods tokens to the tokens of the player.
     * @param kind is the kind of goods.
     * @param count is the number of tokens.
     */
    public void addGoods(Goods kind, int count) {
        goods.merge(kind, count, Integer::sum);
    }

    /**
     * Returns the number of gold ingots that the player has collected.
     * @return the number of ingots.
     */
    public int getGold() {
        return gold;
    }

    /**
     * Adds gold ingots to the ingots of the player.
     * @param count is the number of ingots.
     */
    public void addGold(int count) {
        gold += count;
    }

    /**
     * Returns the number of goods tokens of a kind that the player has.
     * @param kind is the kind of goods.
     * @return the number of tokens.
     */
    public int getGoodsCount(Goods kind) {
        return goods.getOrDefault(kind, 0);
    }

    /**
     * Checks whether the player holds the king token of King and Robber.
     * @return true if the player has the king.
     */
    public boolean hasKing() {
        return king;
    }

    /**
     * Sets whether the player holds the king token.
     * @param value is true if the player has the king.
     */
    public void setKing(boolean value) {
        king = value;
    }

    /**
     * Checks whether the player holds the robber token of King and Robber.
     * @return true if the player has the robber.
     */
    public boolean hasRobber() {
        return robber;
    }

    /**
     * Sets whether the player holds the robber token.
     * @param value is true if the player has the robber.
     */
    public void setRobber(boolean value) {
        robber = value;
    }

    /**
     * Checks whether the player has the abbey tile.
     * @return true if the abbey is part of the game and not placed.
     */
    public boolean hasAbbey() {
        return abbey != null;
    }

    /**
     * Returns the abbey tile of the player.
     * @return the abbey, or null if the player has none.
     */
    public Tile getAbbey() {
        return abbey;
    }

    /**
     * Convenience method for {@link GameSettings#getPlayerColor(int)}.
     * @return the {@link PlayerColor} of this player.
     */
    public PlayerColor getColor() {
        return settings.getPlayerColor(number);
    }

    /**
     * Getter for the amount of free meeples.
     * @return the amount of free meeples.
     */
    public int getFreeMeeples() {
        return freeMeeples;
    }

    /**
     * Returns the number of placed meeples that cannot be retrieved, meaning placed on a field.
     * @return the number of placed fields meeples.
     */
    public int getUnretrievableMeeples() {
        return (int) placedMeeples.stream().filter(it -> it.getType() == TerrainType.FIELDS).count();
    }

    /**
     * Gives read access to the hand of tiles.
     * @return the hand of tiles.
     */
    public Collection<Tile> getHandOfTiles() {
        return new ArrayList<>(handOfTiles);
    }

    /**
     * Grants access to a meeple.
     * @return the meeple.
     */
    public Meeple getMeeple() {
        if (hasFreeMeeples()) {
            freeMeeples--;
            Meeple meeple = new Meeple(this);
            placedMeeples.add(meeple);
            assert placedMeeples.size() <= GameSettings.MAXIMAL_MEEPLES + MeepleKind.values().length;
            return meeple;
        }
        throw new IllegalStateException("No unused meeples are left.");
    }

    /**
     * Checks whether the player still has the large meeple.
     * @return true if the large meeple is part of the game and not placed.
     */
    public boolean hasLargeMeeple() {
        return hasSpecialMeeple(MeepleKind.LARGE);
    }

    /**
     * Checks whether the player still has a meeple of a kind that each player has once.
     * @param kind is the kind.
     * @return true if the meeple is part of the game and not placed.
     */
    public boolean hasSpecialMeeple(MeepleKind kind) {
        return freeSpecialMeeples.contains(kind);
    }

    /**
     * Checks whether the player has a meeple of a kind to place.
     * @param kind is the kind.
     * @return true if a standard meeple or the special meeple of the kind is free.
     */
    public boolean hasMeeple(MeepleKind kind) {
        if (onlyKind != null && kind != onlyKind) {
            return false;
        }
        return kind == MeepleKind.STANDARD ? hasFreeMeeples() : hasSpecialMeeple(kind);
    }

    /**
     * Lets the player offer only one kind of meeple for the moment, for example while a wagon is moved and no other meeple
     * may be placed.
     * @param kind is the only kind that {@link #hasMeeple(MeepleKind)} reports, or null for all kinds.
     */
    public void restrictMeeplesTo(MeepleKind kind) {
        onlyKind = kind;
    }

    /**
     * Checks whether the player has any meeple to place.
     * @return true if a standard or a special meeple is free.
     */
    public boolean canPlaceMeeple() {
        return hasFreeMeeples() || freeSpecialMeeples.stream().anyMatch(it -> !it.isCompanion()); // a builder or pig needs a meeple
    }

    /**
     * Gives the player the large meeple if it is not placed, for mirrors of a game that has it.
     */
    public void grantLargeMeeple() {
        grantSpecialMeeple(MeepleKind.LARGE);
    }

    /**
     * Gives the player a special meeple if it is not placed, for mirrors of a game that has it.
     * @param kind is the kind of the meeple.
     */
    public void grantSpecialMeeple(MeepleKind kind) {
        if (kind.isSpecial() && placedMeeples.stream().noneMatch(it -> it.getKind() == kind)) {
            freeSpecialMeeples.add(kind);
        }
    }

    /**
     * Grants access to the large meeple.
     * @return the large meeple.
     */
    public Meeple getLargeMeeple() {
        return getMeeple(MeepleKind.LARGE);
    }

    /**
     * Grants access to a meeple of any kind.
     * @param kind is the kind of the meeple.
     * @return the meeple.
     */
    public Meeple getMeeple(MeepleKind kind) {
        if (kind == MeepleKind.STANDARD) {
            return getMeeple();
        }
        if (!freeSpecialMeeples.remove(kind)) {
            throw new IllegalStateException("The meeple of the kind " + kind + " is not available.");
        }
        Meeple meeple = new Meeple(this, kind);
        placedMeeples.add(meeple);
        return meeple;
    }

    /**
     * Convenience method for {@link GameSettings#getPlayerName(int)}.
     * @return the name of this player.
     */
    public String getName() {
        return settings.getPlayerName(number);
    }

    /**
     * Getter for number of the player.
     * @return the player number.
     */
    public int getNumber() {
        return number;
    }

    /**
     * Getter for the score of the player.
     * @return the score
     */
    public int getScore() {
        return overallScore;
    }

    /**
     * Getter for a specific terrain score.
     * @param scoreType is the type of the specific terrain score.
     * @return the specific score.
     */
    public int getTerrainScore(TerrainType scoreType) {
        if (terrainSpecificScores.containsKey(scoreType)) {
            return terrainSpecificScores.get(scoreType);
        }
        return -1; // error
    }

    /**
     * Checks whether the player can still place Meeples.
     * @return true if he has at least one free Meeple.
     */
    public boolean hasFreeMeeples() {
        return freeMeeples > 0;
    }

    /**
     * Checks if the hand of the player is full.
     * @return true if full.
     */
    public boolean hasSpaceInHand() {
        return handOfTiles.size() != maximalTiles;
    }

    /**
     * Checks if the hand of the player is full.
     * @return true if full.
     */
    public boolean hasEmptyHand() {
        return handOfTiles.isEmpty();
    }

    /**
     * Returns a meeple after its job is down. Allows the player to place another meeple.
     */
    public void returnMeeple(Meeple meeple) {
        boolean isRemoved = placedMeeples.remove(meeple);
        assert isRemoved;
        if (meeple.getKind().isSpecial()) {
            freeSpecialMeeples.add(meeple.getKind());
        } else {
            freeMeeples++;
        }
    }

    @Override
    public String toString() {
        return "Player[number: " + number + ", score: " + overallScore + ", free meeples: " + freeMeeples + "]";
    }

    private void initializeScores() {
        overallScore = 0;
        terrainSpecificScores = new EnumMap<>(TerrainType.class);
        for (int i = 0; i < TerrainType.values().length - 1; i++) {
            terrainSpecificScores.put(TerrainType.values()[i], 0); // initial scores are zero
        }
    }

    /**
     * Checks whether the player is a human player or an AI player.
     * @return true if it is an AI player.
     */
    public boolean isComputerControlled() {
        return computerControlled;
    }

    /**
     * Hands the player over to the computer or back, for the rest of the round. A new round reads the settings again.
     * @param computerControlled is true if the computer plays this player.
     */
    public void setComputerControlled(boolean computerControlled) {
        this.computerControlled = computerControlled;
    }
}
