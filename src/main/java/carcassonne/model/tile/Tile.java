package carcassonne.model.tile;

import java.util.Arrays;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;

import carcassonne.model.Goods;
import carcassonne.model.Meeple;
import carcassonne.model.MeepleKind;
import carcassonne.model.Player;
import carcassonne.model.grid.GridDirection;
import carcassonne.model.grid.GridSpot;
import carcassonne.model.terrain.RotationDirection;
import carcassonne.model.terrain.TerrainType;
import carcassonne.model.terrain.TileTerrain;
import carcassonne.settings.GameSettings;

/**
 * The tile of a grid.
 * @author Timur Saglam
 */
public class Tile {
    private static final int CASTLE_THRESHOLD = 6; // size required for a castle to have an emblem
    protected GridSpot gridSpot;
    protected Meeple meeple;
    private final TileTerrain terrain;
    private final TileType type;
    private TileRotation rotation;
    private final int rotationLimit;
    private int goldIngots;
    private int towerFloors;
    private Meeple towerMeeple;

    /**
     * Simple constructor.
     * @param type is the specific {@link TileType} that defines the behavior and state of this tile. It contains the onl
     * hard coded information.
     */
    public Tile(TileType type) {
        if (type == null) {
            throw new IllegalArgumentException("Tile type cannot be null");
        }
        this.type = type;
        terrain = new TileTerrain(type);
        rotation = TileRotation.UP;
        meeple = null;
        rotationLimit = TileUtil.rotationLimitFor(type);
    }

    /**
     * Checks whether the tile has same terrain on a specific side to another tile.
     * @param direction is the specific direction.
     * @param other is the other tile.
     * @return true if it has same terrain.
     */
    public boolean canConnectTo(GridDirection direction, Tile other) {
        return isAbbey() || other.isAbbey() || getTerrain(direction) == other.getTerrain(direction.opposite());
    }

    /**
     * Checks whether this is the abbey, which fits into any hole of the grid and completes the features around it.
     * @return true if it is.
     */
    public final boolean isAbbey() {
        return type == TileType.Abbey;
    }

    /**
     * Checks whether this is a tile of The Gold Mines, which makes its player place two gold ingots.
     * @return true if the tile shows a gold symbol.
     */
    public final boolean isGoldMine() {
        return type.hasMark(TileMark.GOLD);
    }

    /**
     * Returns the number of gold ingots that lie on this tile.
     * @return the number of ingots.
     */
    public int getGoldIngots() {
        return goldIngots;
    }

    /**
     * Puts one more gold ingot on this tile.
     */
    public void addGoldIngot() {
        goldIngots++;
    }

    /**
     * Takes all gold ingots from this tile.
     * @return the number of ingots that lay on it.
     */
    public int takeGoldIngots() {
        int taken = goldIngots;
        goldIngots = 0;
        return taken;
    }

    /**
     * Returns the number of emblems of this tile.
     * @return 0 if the tile has no emblem, 2 for the tile with two, otherwise 1.
     */
    public final int getEmblems() {
        if (!hasEmblem()) {
            return 0;
        }
        return type.hasMark(TileMark.DOUBLE_EMBLEM) ? 2 : 1;
    }

    /**
     * Returns the number of emblems of the city that has a position of this tile. A tile with two cities and one emblem has
     * it on one of them.
     * @param position is a position of the city on the tile.
     * @return the number of emblems of that city.
     */
    public final int getEmblems(GridDirection position) {
        GridDirection emblemPosition = turned(TileLinks.emblemPositionOf(type));
        if (emblemPosition != null && !hasConnection(position, emblemPosition)) {
            return 0;
        }
        return getEmblems();
    }

    /**
     * Returns the goods that a city of this tile shows.
     * @return the goods, or empty if the tile shows none.
     */
    public final Optional<Goods> getGoods() {
        return type.getGoods();
    }

    /**
     * Returns a side of the city with the goods, as the tile is rotated now.
     * @return the side, or null if the tile shows no goods.
     */
    public final GridDirection getGoodsPosition() {
        return turned(type.getGoodsPosition());
    }

    // a position of the tile type as the tile is rotated now
    private GridDirection turned(GridDirection position) {
        GridDirection result = position;
        for (int turn = 0; result != null && turn < rotation.ordinal(); turn++) {
            result = result.nextDirectionTo(RotationDirection.RIGHT).nextDirectionTo(RotationDirection.RIGHT); // a quarter turn
        }
        return result;
    }

    /**
     * Getter for spot where the tile is placed
     * @return the grid spot, or null if it is not placed yet.
     * @see Tile#isPlaced()
     */
    public GridSpot getGridSpot() {
        return gridSpot;
    }

    /**
     * Getter for the meeple of the tile.
     * @return the meeple.
     */
    public Meeple getMeeple() {
        return meeple;
    }

    /**
     * return the terrain type on the tile in the specific direction.
     * @param direction is the specific direction.
     * @return the terrain type, or null if the direction is not mapped.
     */
    public TerrainType getTerrain(GridDirection direction) {
        return terrain.at(direction);
    }

    /**
     * Getter for the tile type.
     * @return the type
     */
    public TileType getType() {
        return type;
    }

    /**
     * Returns the rotations that result in distinct orientations of this tile, which depends on its symmetry.
     * @return the distinct rotations, between one and four.
     */
    public Collection<TileRotation> getPossibleRotations() {
        return EnumSet.allOf(TileRotation.class).stream().filter(it -> it.ordinal() < rotationLimit).toList();
    }

    /**
     * Getter for the rotation.
     * @return the rotation.
     */
    public TileRotation getRotation() {
        return rotation;
    }

    /**
     * Getter for image index, which is the rotation ordinal but limited to the rotation limit (meaning the number of image
     * files for this tile).
     * @return the image index.
     */
    public int getImageIndex() {
        return rotation.ordinal() % rotationLimit;
    }

    /**
     * Checks whether the terrain of the tile connected from a specific grid direction to another specific grid direction.
     * @param from is a specific grid direction.
     * @param to is a specific grid direction.
     * @return true if the terrain connected.
     */
    public boolean hasConnection(GridDirection from, GridDirection to) {
        return terrain.isConnected(from, to);
    }

    /**
     * Checks whether the inn of this tile is on the road that leaves the tile on a side. Tiles with one road have their inn
     * on that road. At the small road junction the inn counts for the two roads next to the field side, not for the road
     * opposite of it.
     * @param side is a side of the tile.
     * @return true if the road on that side has the inn.
     */
    public boolean hasInnAt(GridDirection side) {
        if (!type.hasMark(TileMark.INN) || terrain.at(side) != TerrainType.ROAD) {
            return false;
        }
        if (type != TileType.RoadJunctionSmallInn) {
            return true;
        }
        List<GridDirection> sides = GridDirection.directNeighbors();
        for (int i = 0; i < sides.size(); i++) {
            if (terrain.at(sides.get(i)) == TerrainType.FIELDS) {
                return side != sides.get((i + 2) % sides.size());
            }
        }
        return false;
    }

    /**
     * Checks whether this tile has a meeple.
     * @return true if it has a meeple
     */
    public boolean hasMeeple() {
        return meeple != null;
    }

    /**
     * Checks whether a meeple can be potentially placed on a specific position by its terrain.
     * @param direction is the specific position on the tile.
     * @return if it can be potentially placed. Does not check whether enemy players sit on the pattern.
     */
    public boolean hasMeepleSpot(GridDirection direction) {
        return terrain.getMeepleSpots().contains(direction);
    }

    /**
     * Determines whether this tile has an emblem. Tile types can fix the emblem, otherwise only large castle tiles have
     * one.
     * @return true if it has an emblem, which doubles the points of this tile.
     */
    public final boolean hasEmblem() {
        if (type.getFixedEmblem().isPresent()) {
            return type.getFixedEmblem().get();
        }
        int castleSize = 0;
        for (GridDirection direction : GridDirection.values()) {
            if (TerrainType.CASTLE.equals(terrain.at(direction))) {
                castleSize++;
            }
        }
        return castleSize >= CASTLE_THRESHOLD;
    }

    /**
     * Checks if the tile is already placed.
     * @return true if it is placed.
     */
    public boolean isPlaced() {
        return gridSpot != null;
    }

    /**
     * Checks whether a meeple of a specific player can be placed on a specific position on this tile.
     * @param position is the specific position on the tile.
     * @param player is the player in question.
     * @param settings are the game settings to determine if fortifying is allowed.
     * @return true if a meeple can be placed.
     */
    public boolean allowsPlacingMeeple(GridDirection position, Player player, GameSettings settings) {
        TerrainType terrainType = getTerrain(position);
        boolean placeable = false;
        if (isPlaced()) { // placing meeples on tiles that are not placed is not possible
            if (terrainType == TerrainType.MONASTERY) {
                placeable = true; // you can always place on a monastery
            } else if (terrainType != TerrainType.OTHER && terrainType != TerrainType.RIVER) {
                placeable = getGridSpot().createPattern(position).allowsPlacingMeeple(player, settings);
            }
        }
        return placeable;
    }

    /**
     * Checks whether a meeple of a kind of a specific player can be placed on a specific position on this tile. Besides the
     * rules for every meeple, the mayor only stands in castles and the wagon not in fields. The barn stands on a corner
     * where four tiles meet in a field, even if farmers are there, but not if there is a barn already.
     * @param position is the specific position on the tile.
     * @param player is the player in question.
     * @param kind is the kind of the meeple.
     * @param settings are the game settings to determine if fortifying is allowed.
     * @return true if a meeple can be placed.
     */
    public boolean allowsPlacingMeeple(GridDirection position, Player player, MeepleKind kind, GameSettings settings) {
        if (kind.isCompanion()) {
            return false; // the builder and the pig stand next to a meeple
        }
        if (kind == MeepleKind.BARN) {
            return isPlaced() && gridSpot.getGrid().isFieldJunction(gridSpot, position) && !gridSpot.createPattern(position).hasBarn();
        }
        TerrainType terrainType = getTerrain(position);
        boolean allowedTerrain = switch (kind) {
            case MAYOR -> terrainType == TerrainType.CASTLE;
            case WAGON -> terrainType != TerrainType.FIELDS;
            default -> true;
        };
        return allowedTerrain && allowsPlacingMeeple(position, player, settings);
    }

    /**
     * Places a meeple on the tile, if the tile has not already one placed.
     * @param player is the player whose meeple is going to be set.
     * @param position is the position of the meeple on the tile.
     */
    public void placeMeeple(Player player, GridDirection position, GameSettings settings) {
        placeMeeple(player, position, MeepleKind.STANDARD, settings);
    }

    /**
     * Places a standard or the large meeple of a player on a position of this tile.
     * @param player is the owner of the meeple.
     * @param position is the position on the tile.
     * @param large is true to place the large meeple.
     * @param settings are the game settings.
     */
    public void placeMeeple(Player player, GridDirection position, boolean large, GameSettings settings) {
        placeMeeple(player, position, large ? MeepleKind.LARGE : MeepleKind.STANDARD, settings);
    }

    /**
     * Places a meeple of a player on a position of this tile.
     * @param player is the owner of the meeple.
     * @param position is the position on the tile.
     * @param kind is the kind of the meeple.
     * @param settings are the game settings.
     */
    public void placeMeeple(Player player, GridDirection position, MeepleKind kind, GameSettings settings) {
        placeMeeple(player, position, player.getMeeple(kind), settings);
    }

    /**
     * Checks whether a player can put the builder or the pig next to a meeple of a kind on a position of this tile. The
     * builder goes with a standard or large meeple on a road or castle, the pig with one on a field.
     * @param position is the position of the meeple.
     * @param player is the player in question.
     * @param kind is the kind of the meeple, which is the standard or the large meeple.
     * @param companion is the builder or the pig.
     * @return true if the player has the companion and it fits.
     */
    public boolean allowsCompanion(GridDirection position, Player player, MeepleKind kind, MeepleKind companion) {
        TerrainType terrainType = getTerrain(position);
        boolean fits = switch (companion) {
            case BUILDER -> terrainType == TerrainType.ROAD || terrainType == TerrainType.CASTLE;
            case PIG -> terrainType == TerrainType.FIELDS;
            default -> false;
        };
        return fits && (kind == MeepleKind.STANDARD || kind == MeepleKind.LARGE) && player.hasMeeple(companion);
    }

    /**
     * Places a meeple of a player on a position of this tile and puts a builder or pig next to it.
     * @param player is the owner of the meeple.
     * @param position is the position on the tile.
     * @param kind is the kind of the meeple.
     * @param companion is the builder or the pig, or null for none.
     * @param settings are the game settings.
     */
    public void placeMeeple(Player player, GridDirection position, MeepleKind kind, MeepleKind companion, GameSettings settings) {
        if (companion != null && !allowsCompanion(position, player, kind, companion)) {
            throw new IllegalArgumentException("The " + companion + " does not fit next to a " + kind + " at " + position);
        }
        placeMeeple(player, position, kind, settings);
        if (companion != null) {
            meeple.setCompanion(player.getMeeple(companion));
        }
    }

    /**
     * Checks whether any meeple of a player, which the player still has, can be placed on a position on this tile.
     * @param position is the specific position on the tile.
     * @param player is the player in question.
     * @param settings are the game settings.
     * @return true if at least one kind of meeple can be placed.
     */
    public boolean allowsPlacingAnyMeeple(GridDirection position, Player player, GameSettings settings) {
        return Arrays.stream(MeepleKind.values()).anyMatch(it -> player.hasMeeple(it) && allowsPlacingMeeple(position, player, it, settings));
    }

    public void placeMeeple(Player player, GridDirection position, Meeple meeple, GameSettings settings) {
        if (this.meeple != null || !allowsPlacingMeeple(position, player, meeple.getKind(), settings)) {
            throw new IllegalArgumentException("Tile can not have already a meeple placed on it: " + this);
        }
        this.meeple = meeple;
        meeple.setLocation(gridSpot);
        meeple.setPosition(position);
    }

    /**
     * Removes and returns the meeple from the tile. Calls Meeple.removePlacement.
     */
    public void removeMeeple() {
        if (meeple == null) {
            throw new IllegalStateException("Meeple has already been removed.");
        }
        meeple.removePlacement();
        meeple = null;
    }

    /**
     * Checks whether the tile has a foundation where a tower can be built.
     * @return true for the tiles of The Tower.
     */
    public final boolean hasTowerFoundation() {
        return type.hasMark(TileMark.TOWER);
    }

    /**
     * Returns the number of floors of the tower on this tile.
     * @return the number of floors, 0 if no tower was started.
     */
    public int getTowerFloors() {
        return towerFloors;
    }

    /**
     * Returns the meeple that stands on the tower of this tile and closes it.
     * @return the meeple, or null if the tower is open.
     */
    public Meeple getTowerMeeple() {
        return towerMeeple;
    }

    /**
     * Checks whether more floors can be built on this tile or a meeple can close its tower.
     * @return true if the tile has a foundation and no meeple stands on its tower.
     */
    public boolean isTowerOpen() {
        return hasTowerFoundation() && towerMeeple == null;
    }

    /**
     * Builds one more floor on the tower of this tile.
     */
    public void addTowerFloor() {
        if (!isTowerOpen()) {
            throw new IllegalStateException("No floor can be built on " + this);
        }
        towerFloors++;
    }

    /**
     * Puts a meeple on the tower of this tile, which closes the tower.
     * @param tower is the meeple.
     */
    public void placeTowerMeeple(Meeple tower) {
        if (!isTowerOpen() || towerFloors == 0) {
            throw new IllegalStateException("No meeple can stand on the tower of " + this);
        }
        towerMeeple = tower;
        tower.setLocation(gridSpot);
        tower.setPosition(GridDirection.CENTER);
        tower.setOnTower(true);
    }

    /**
     * Takes the meeple of this tile off the board for good, because a tower captured it. The owner does not get it back.
     * @return the meeple.
     */
    public Meeple captureMeeple() {
        if (meeple == null) {
            throw new IllegalStateException("There is no meeple to capture on " + this);
        }
        Meeple captured = meeple;
        meeple = null;
        captured.leaveBoard();
        return captured;
    }

    /**
     * Takes the meeple from the tower of this tile off the board for good, because a tower captured it. The tower is open
     * again.
     * @return the meeple.
     */
    public Meeple captureTowerMeeple() {
        if (towerMeeple == null) {
            throw new IllegalStateException("There is no meeple on the tower of " + this);
        }
        Meeple captured = towerMeeple;
        towerMeeple = null;
        captured.leaveBoard();
        return captured;
    }

    /**
     * Turns a tile 90 degree to the left.
     */
    public void rotateLeft() {
        terrain.rotateLeft();
        rotation = rotation.rotate(RotationDirection.LEFT);
    }

    /**
     * Turns a tile 90 degree to the right.
     */
    public void rotateRight() {
        terrain.rotateRight(); // TODO (MEDIUM) [PERFORMANCE] can get fairly expensive when executed often.
        rotation = rotation.rotate(RotationDirection.RIGHT);
    }

    /**
     * Turns a tile 90 degree to the right.
     */
    public void rotateTo(TileRotation targetRotation) {
        while (rotation != targetRotation) {
            rotateRight();
        }
    }

    /**
     * Gives the tile the position where it has been placed.
     * @param spot is the {@link GridSpot} where the tile was placed.
     */
    public void setPosition(GridSpot spot) {
        if (spot == null) {
            throw new IllegalArgumentException("Position can't be null, tile cannot be removed.");
        }
        gridSpot = spot;
    }

    @Override
    public String toString() {
        return type + getClass().getSimpleName() + "[coordinates: " + gridSpot + ", Meeple: " + meeple + "]";
    }
}