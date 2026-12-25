package carcassonne.model.tile;

import static carcassonne.model.terrain.TerrainType.CASTLE;
import static carcassonne.model.terrain.TerrainType.FIELDS;
import static carcassonne.model.terrain.TerrainType.MONASTERY;
import static carcassonne.model.terrain.TerrainType.OTHER;
import static carcassonne.model.terrain.TerrainType.RIVER;
import static carcassonne.model.terrain.TerrainType.ROAD;
import static carcassonne.model.tile.TileMark.CASTLE_ENTRIES;
import static carcassonne.model.tile.TileMark.CATHEDRAL;
import static carcassonne.model.tile.TileMark.DOUBLE_EMBLEM;
import static carcassonne.model.tile.TileMark.GOLD;
import static carcassonne.model.tile.TileMark.INN;
import static carcassonne.model.tile.TileMark.PRINTED_EMBLEM;
import static carcassonne.model.tile.TileMark.TOWER;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

import carcassonne.model.Goods;
import carcassonne.model.grid.GridDirection;
import carcassonne.model.terrain.TerrainType;
import carcassonne.util.Messages;

/**
 * Enumeration for the specific type of tiles. It allows easy construction of tile objects. This enum show the entirety
 * of hard-coded data in this game. Everything else is algorithmically calculated from this data (e.g. tile placement,
 * emblems, pattern completion). Values use lower case for easy image importing.
 * @author Timur
 */
public enum TileType { // TODO (MEDIUM) [STYLE] rename enum values and tile image resources.
    Null(0, OTHER, OTHER, OTHER, OTHER, OTHER, OTHER, OTHER, OTHER, OTHER),
    CastleCenter(1, CASTLE, CASTLE, CASTLE, CASTLE, CASTLE, CASTLE, CASTLE, CASTLE, CASTLE),
    CastleCenterEntry(3, CASTLE, CASTLE, ROAD, CASTLE, CASTLE, FIELDS, FIELDS, CASTLE, CASTLE),
    CastleCenterSide(4, CASTLE, CASTLE, FIELDS, CASTLE, CASTLE, FIELDS, FIELDS, CASTLE, CASTLE),
    CastleEdge(5, CASTLE, CASTLE, FIELDS, FIELDS, CASTLE, FIELDS, FIELDS, FIELDS, FIELDS),
    CastleEdgeRoad(4, CASTLE, CASTLE, ROAD, ROAD, CASTLE, FIELDS, FIELDS, FIELDS, ROAD),
    CastleSides(3, CASTLE, FIELDS, CASTLE, FIELDS, FIELDS, FIELDS, FIELDS, FIELDS, FIELDS),
    CastleSidesEdge(2, CASTLE, FIELDS, FIELDS, CASTLE, FIELDS, FIELDS, FIELDS, OTHER, FIELDS),
    CastleTube(2, FIELDS, CASTLE, FIELDS, CASTLE, FIELDS, FIELDS, FIELDS, FIELDS, CASTLE),
    CastleWall(5, CASTLE, FIELDS, FIELDS, FIELDS, FIELDS, FIELDS, FIELDS, FIELDS, FIELDS),
    CastleWallCurveLeft(3, CASTLE, FIELDS, ROAD, ROAD, FIELDS, FIELDS, FIELDS, FIELDS, ROAD),
    CastleWallCurveRight(3, CASTLE, ROAD, ROAD, FIELDS, FIELDS, FIELDS, FIELDS, FIELDS, ROAD),
    CastleWallJunction(3, CASTLE, ROAD, ROAD, ROAD, FIELDS, FIELDS, FIELDS, FIELDS, OTHER),
    CastleWallRoad(4, CASTLE, ROAD, FIELDS, ROAD, FIELDS, FIELDS, FIELDS, FIELDS, ROAD),
    Monastery(4, FIELDS, FIELDS, FIELDS, FIELDS, FIELDS, FIELDS, FIELDS, FIELDS, MONASTERY),
    MonasteryRoad(2, FIELDS, FIELDS, ROAD, FIELDS, FIELDS, FIELDS, FIELDS, FIELDS, MONASTERY),
    Road(7, ROAD, FIELDS, ROAD, FIELDS, FIELDS, FIELDS, FIELDS, FIELDS, ROAD),
    RoadCurve(8, FIELDS, FIELDS, ROAD, ROAD, FIELDS, FIELDS, FIELDS, FIELDS, ROAD),
    RoadJunctionLarge(1, ROAD, ROAD, ROAD, ROAD, FIELDS, FIELDS, FIELDS, FIELDS, OTHER),
    RoadJunctionSmall(3, FIELDS, ROAD, ROAD, ROAD, FIELDS, FIELDS, FIELDS, FIELDS, OTHER),
    RoadCrossLarge(0, ROAD, ROAD, ROAD, ROAD, FIELDS, FIELDS, FIELDS, FIELDS, ROAD),
    RoadCrossSmall(2, FIELDS, ROAD, ROAD, ROAD, FIELDS, FIELDS, FIELDS, FIELDS, ROAD),
    CastleTubeEntries(1, ROAD, CASTLE, ROAD, CASTLE, FIELDS, FIELDS, FIELDS, FIELDS, CASTLE),
    CastleTubeEntry(1, FIELDS, CASTLE, ROAD, CASTLE, FIELDS, FIELDS, FIELDS, FIELDS, CASTLE),
    MonasteryCastle(1, CASTLE, CASTLE, CASTLE, CASTLE, CASTLE, CASTLE, CASTLE, CASTLE, MONASTERY),
    MonasteryJunction(1, ROAD, ROAD, ROAD, ROAD, FIELDS, FIELDS, FIELDS, FIELDS, MONASTERY),
    CastleSidesRoad(2, CASTLE, ROAD, CASTLE, ROAD, FIELDS, FIELDS, FIELDS, FIELDS, ROAD),
    CastleSidesEdgeRoad(1, CASTLE, ROAD, ROAD, CASTLE, FIELDS, FIELDS, FIELDS, OTHER, ROAD),
    CastleSidesQuad(1, CASTLE, CASTLE, CASTLE, CASTLE, OTHER, OTHER, OTHER, OTHER, FIELDS),
    RoadEnd(1, FIELDS, FIELDS, ROAD, FIELDS, FIELDS, FIELDS, FIELDS, FIELDS, OTHER),
    CastleCenterSides(1, FIELDS, FIELDS, CASTLE, FIELDS, OTHER, OTHER, OTHER, OTHER, CASTLE),
    CastleMini(1, FIELDS, FIELDS, ROAD, FIELDS, FIELDS, FIELDS, FIELDS, FIELDS, CASTLE),
    CastleWallEntryLeft(1, CASTLE, FIELDS, FIELDS, ROAD, FIELDS, FIELDS, FIELDS, FIELDS, ROAD),
    CastleWallEntryRight(1, CASTLE, ROAD, FIELDS, FIELDS, FIELDS, FIELDS, FIELDS, FIELDS, ROAD),
    CastleWallEntry(2, CASTLE, FIELDS, ROAD, FIELDS, FIELDS, FIELDS, FIELDS, FIELDS, ROAD),

    // Variants that differ from another type only by the emblem. They are not in the default stack, the official preset
    // uses them.
    CastleCenterEntryPlain(0, CastleCenterEntry, false),
    CastleCenterSidePlain(0, CastleCenterSide, false),
    CastleEdgePennant(0, CastleEdge, true),
    CastleEdgeRoadPennant(0, CastleEdgeRoad, true),
    CastleTubePennant(0, CastleTube, true),

    // Tiles of Inns and Cathedrals that the base tiles do not cover. Not in the default stack: the expansion adds them.
    CathedralCenter(0, false, Set.of(CATHEDRAL), CASTLE, CASTLE, CASTLE, CASTLE, CASTLE, CASTLE, CASTLE, CASTLE, CASTLE),
    MonasteryRoadPair(0, false, Set.of(), FIELDS, ROAD, FIELDS, ROAD, FIELDS, FIELDS, FIELDS, FIELDS, MONASTERY),
    CastleTriple(0, false, Set.of(), CASTLE, CASTLE, FIELDS, CASTLE, OTHER, FIELDS, FIELDS, OTHER, FIELDS),
    CastleEdgeAndSide(0, true, Set.of(PRINTED_EMBLEM), CASTLE, FIELDS, CASTLE, CASTLE, FIELDS, FIELDS, OTHER, CASTLE, FIELDS),
    CastleWedge(0, false, Set.of(), CASTLE, FIELDS, FIELDS, FIELDS, CASTLE, OTHER, FIELDS, FIELDS, CASTLE),
    CastleEdgeEntry(0, false, Set.of(), CASTLE, ROAD, FIELDS, CASTLE, FIELDS, FIELDS, FIELDS, CASTLE, ROAD),
    CastleTubeEntriesPennant(0, true, Set.of(PRINTED_EMBLEM), ROAD, CASTLE, ROAD, CASTLE, FIELDS, FIELDS, FIELDS, FIELDS, CASTLE),
    CastleEdgeEntryInn(0, false, Set.of(INN), CASTLE, FIELDS, ROAD, CASTLE, FIELDS, FIELDS, FIELDS, CASTLE, ROAD),
    CastleWallCurveInn(0, false, Set.of(INN), CASTLE, FIELDS, ROAD, ROAD, FIELDS, FIELDS, FIELDS, FIELDS, ROAD),
    CastleEdgeRoadInnPennant(0, true, Set.of(INN, PRINTED_EMBLEM), CASTLE, ROAD, ROAD, CASTLE, FIELDS, FIELDS, FIELDS, CASTLE, ROAD),
    RoadJunctionSmallInn(0, false, Set.of(INN), FIELDS, ROAD, ROAD, ROAD, FIELDS, FIELDS, FIELDS, FIELDS, OTHER),
    RoadInn(0, false, Set.of(INN), FIELDS, ROAD, FIELDS, ROAD, FIELDS, FIELDS, FIELDS, FIELDS, ROAD),
    RoadCurveInn(0, false, Set.of(INN), FIELDS, FIELDS, ROAD, ROAD, FIELDS, FIELDS, FIELDS, FIELDS, ROAD),
    CastleCrossing(0, false, Set.of(CASTLE_ENTRIES), CASTLE, ROAD, CASTLE, ROAD, FIELDS, FIELDS, FIELDS, FIELDS, OTHER),
    RoadCurves(0, false, Set.of(), ROAD, ROAD, ROAD, ROAD, FIELDS, FIELDS, FIELDS, FIELDS, OTHER),

    // Tiles of Abbey and Mayor, with the art of the classic edition. The abbey is not part of the stack: every player has
    // one, and its quantity only switches it on. The pockets of fields that the cities enclose are fields of their own, and
    // TileLinks keeps apart the cities and roads that cross on a bridge.
    Abbey(0, false, Set.of(), OTHER, OTHER, OTHER, OTHER, OTHER, OTHER, OTHER, OTHER, MONASTERY),
    MonasteryCrossroads(0, false, Set.of(), ROAD, ROAD, ROAD, ROAD, FIELDS, FIELDS, FIELDS, FIELDS, MONASTERY),
    RoadFarmhouse(0, false, Set.of(), FIELDS, FIELDS, ROAD, FIELDS, FIELDS, FIELDS, FIELDS, FIELDS, OTHER),
    CastleGateRoadLeft(0, false, Set.of(), CASTLE, FIELDS, FIELDS, ROAD, FIELDS, FIELDS, FIELDS, FIELDS, ROAD),
    CastleGateCurveLeft(0, false, Set.of(CASTLE_ENTRIES), CASTLE, FIELDS, ROAD, ROAD, FIELDS, FIELDS, FIELDS, FIELDS, ROAD),
    CastleGateCurveRight(0, false, Set.of(CASTLE_ENTRIES), CASTLE, ROAD, ROAD, FIELDS, FIELDS, FIELDS, FIELDS, FIELDS, ROAD),
    RoadRoundabout(0, false, Set.of(), ROAD, ROAD, FIELDS, ROAD, FIELDS, FIELDS, FIELDS, FIELDS, ROAD),
    CastleCornerRoadEnds(0, false, Set.of(CASTLE_ENTRIES), CASTLE, ROAD, ROAD, CASTLE, FIELDS, FIELDS, FIELDS, OTHER, OTHER),
    CastleTubeGatesPennant(0, true, Set.of(PRINTED_EMBLEM), ROAD, CASTLE, ROAD, CASTLE, FIELDS, FIELDS, FIELDS, FIELDS, CASTLE),
    CastleArmsPennant(0, true, Set.of(PRINTED_EMBLEM), FIELDS, FIELDS, FIELDS, CASTLE, CASTLE, CASTLE, CASTLE, FIELDS, CASTLE),
    CastleDoublePennant(0, true, Set.of(PRINTED_EMBLEM, DOUBLE_EMBLEM), CASTLE, CASTLE, CASTLE, CASTLE, CASTLE, CASTLE, CASTLE, CASTLE, CASTLE),
    CastleBridgeSidePennant(0, true, Set.of(PRINTED_EMBLEM), CASTLE, CASTLE, FIELDS, CASTLE, FIELDS, FIELDS, FIELDS, FIELDS, CASTLE),
    CastleBridgeQuadPennant(0, true, Set.of(PRINTED_EMBLEM), CASTLE, CASTLE, CASTLE, CASTLE, FIELDS, FIELDS, FIELDS, FIELDS, CASTLE),

    // River tiles. The spring is the first tile of the grid and not part of the stack, the lake ends the river.
    RiverSpring(0, false, Set.of(), FIELDS, RIVER, FIELDS, FIELDS, FIELDS, FIELDS, FIELDS, FIELDS, FIELDS),
    RiverLake(0, false, Set.of(), FIELDS, FIELDS, FIELDS, RIVER, FIELDS, FIELDS, FIELDS, FIELDS, FIELDS),
    RiverCastles(0, false, Set.of(), CASTLE, RIVER, CASTLE, RIVER, FIELDS, FIELDS, FIELDS, FIELDS, RIVER),
    RiverCastleRoad(0, false, Set.of(), CASTLE, RIVER, ROAD, RIVER, FIELDS, FIELDS, FIELDS, FIELDS, ROAD),
    RiverMonasteryRoad(0, false, Set.of(), FIELDS, RIVER, ROAD, RIVER, FIELDS, FIELDS, FIELDS, FIELDS, MONASTERY),
    RiverRoadCross(0, false, Set.of(), RIVER, ROAD, RIVER, ROAD, FIELDS, FIELDS, FIELDS, FIELDS, ROAD),
    RiverStraight(0, false, Set.of(), FIELDS, RIVER, FIELDS, RIVER, FIELDS, FIELDS, FIELDS, FIELDS, RIVER),
    RiverCastleCurve(0, false, Set.of(), CASTLE, RIVER, RIVER, CASTLE, FIELDS, FIELDS, FIELDS, CASTLE, RIVER),
    RiverRoadCurve(0, false, Set.of(), ROAD, ROAD, RIVER, RIVER, FIELDS, FIELDS, FIELDS, FIELDS, ROAD),
    RiverCurve(0, false, Set.of(), FIELDS, FIELDS, RIVER, RIVER, FIELDS, FIELDS, FIELDS, FIELDS, RIVER),

    // Tiles of Traders and Builders, with the art of the classic edition. The city that shows goods gives one token to the
    // player who completes it. The position is a side of that city. TileLinks keeps apart the city tube and the small city
    // under it, and the roads that cross on a bridge.
    CastleEdgeGrain(0, Goods.GRAIN, GridDirection.NORTH, CASTLE, FIELDS, FIELDS, CASTLE, FIELDS, FIELDS, FIELDS, CASTLE, FIELDS),
    CastleEdgeWine(0, Goods.WINE, GridDirection.NORTH, CASTLE, FIELDS, FIELDS, CASTLE, FIELDS, FIELDS, FIELDS, CASTLE, FIELDS),
    CastleTubeBaseCloth(0, Goods.CLOTH, GridDirection.WEST, FIELDS, CASTLE, CASTLE, CASTLE, FIELDS, FIELDS, FIELDS, FIELDS, CASTLE),
    CastleTubeBaseWine(0, Goods.WINE, GridDirection.WEST, FIELDS, CASTLE, CASTLE, CASTLE, FIELDS, FIELDS, FIELDS, FIELDS, CASTLE),
    CastleCenterSideGrain(0, Goods.GRAIN, GridDirection.NORTH, CASTLE, CASTLE, FIELDS, CASTLE, CASTLE, FIELDS, FIELDS, CASTLE, CASTLE),
    CastleThreeCloth(0, Goods.CLOTH, GridDirection.NORTH, CASTLE, CASTLE, CASTLE, CASTLE, FIELDS, FIELDS, FIELDS, CASTLE, FIELDS),
    CastleEdgeRoadsCloth(
            0,
            Goods.CLOTH,
            GridDirection.NORTH,
            Set.of(CASTLE_ENTRIES),
            CASTLE,
            ROAD,
            ROAD,
            CASTLE,
            FIELDS,
            FIELDS,
            FIELDS,
            CASTLE,
            OTHER),
    CastleEdgeRoadsWine(
            0,
            Goods.WINE,
            GridDirection.NORTH,
            Set.of(CASTLE_ENTRIES),
            CASTLE,
            ROAD,
            ROAD,
            CASTLE,
            FIELDS,
            FIELDS,
            FIELDS,
            CASTLE,
            OTHER),
    CastleEdgeBaseRoadCloth(0, Goods.CLOTH, GridDirection.NORTH, CASTLE, ROAD, CASTLE, CASTLE, FIELDS, FIELDS, OTHER, CASTLE, ROAD),
    CastleEdgeBaseRoadGrain(0, Goods.GRAIN, GridDirection.NORTH, CASTLE, ROAD, CASTLE, CASTLE, FIELDS, FIELDS, OTHER, CASTLE, ROAD),
    CastleEdgeEntryCloth(0, Goods.CLOTH, GridDirection.NORTH, CASTLE, ROAD, FIELDS, CASTLE, FIELDS, FIELDS, FIELDS, CASTLE, ROAD),
    CastleEdgeEntryWine(0, Goods.WINE, GridDirection.NORTH, CASTLE, ROAD, FIELDS, CASTLE, FIELDS, FIELDS, FIELDS, CASTLE, ROAD),
    CastleCenterEntryWine(0, Goods.WINE, GridDirection.NORTH, CASTLE, CASTLE, ROAD, CASTLE, CASTLE, FIELDS, FIELDS, CASTLE, CASTLE),
    CastleCornersWine(0, Goods.WINE, GridDirection.NORTH, CASTLE, CASTLE, CASTLE, CASTLE, FIELDS, CASTLE, FIELDS, CASTLE, FIELDS),
    CastleTubeWine(0, Goods.WINE, GridDirection.WEST, FIELDS, CASTLE, FIELDS, CASTLE, FIELDS, FIELDS, FIELDS, FIELDS, CASTLE),
    CastleWallRoadEnd(0, false, Set.of(), CASTLE, ROAD, FIELDS, FIELDS, FIELDS, FIELDS, FIELDS, FIELDS, ROAD),
    CastleTubeEntryGrain(0, Goods.GRAIN, GridDirection.WEST, FIELDS, CASTLE, ROAD, CASTLE, FIELDS, FIELDS, FIELDS, FIELDS, CASTLE),
    CastleTubeEntryWine(0, Goods.WINE, GridDirection.WEST, FIELDS, CASTLE, ROAD, CASTLE, FIELDS, FIELDS, FIELDS, FIELDS, CASTLE),
    CastleTubeRoadsWine(0, Goods.WINE, GridDirection.WEST, ROAD, CASTLE, ROAD, CASTLE, FIELDS, FIELDS, FIELDS, FIELDS, CASTLE),
    MonasteryRoadsThree(0, false, Set.of(), FIELDS, ROAD, ROAD, ROAD, FIELDS, FIELDS, FIELDS, FIELDS, MONASTERY),
    CastleEdgeRoadGrain(0, Goods.GRAIN, GridDirection.NORTH, CASTLE, FIELDS, ROAD, CASTLE, FIELDS, FIELDS, FIELDS, CASTLE, ROAD),
    CastleEdgeRoadGrainAlt(0, Goods.GRAIN, GridDirection.NORTH, CASTLE, FIELDS, ROAD, CASTLE, FIELDS, FIELDS, FIELDS, CASTLE, ROAD),
    CastleWallRoadsEnd(0, false, Set.of(CASTLE_ENTRIES), CASTLE, FIELDS, ROAD, ROAD, FIELDS, FIELDS, FIELDS, FIELDS, OTHER),
    RoadCrossing(0, false, Set.of(), ROAD, ROAD, ROAD, ROAD, FIELDS, FIELDS, FIELDS, FIELDS, OTHER),

    // Tiles of The Gold Mines, with the art of the classic edition. Each shows a gold symbol.
    GoldMonasteryCurve(0, false, Set.of(GOLD), FIELDS, ROAD, ROAD, FIELDS, FIELDS, FIELDS, FIELDS, FIELDS, MONASTERY),
    GoldMonasteryCastle(0, false, Set.of(GOLD), CASTLE, FIELDS, FIELDS, CASTLE, FIELDS, FIELDS, FIELDS, CASTLE, MONASTERY),
    GoldMonasteryCastleRoad(0, false, Set.of(GOLD), CASTLE, ROAD, ROAD, CASTLE, FIELDS, FIELDS, FIELDS, CASTLE, MONASTERY),
    GoldMonasteryRoads(0, false, Set.of(GOLD), ROAD, ROAD, ROAD, ROAD, FIELDS, FIELDS, FIELDS, FIELDS, MONASTERY),
    GoldRoadCurves(0, false, Set.of(GOLD), ROAD, ROAD, ROAD, ROAD, FIELDS, FIELDS, FIELDS, FIELDS, OTHER),
    GoldCastleEdgeRoad(0, false, Set.of(GOLD), CASTLE, ROAD, ROAD, CASTLE, FIELDS, FIELDS, FIELDS, CASTLE, ROAD),
    GoldCastleTubeRoads(0, false, Set.of(GOLD), ROAD, CASTLE, ROAD, CASTLE, FIELDS, FIELDS, FIELDS, FIELDS, CASTLE),
    GoldRoadCrossing(0, false, Set.of(GOLD), ROAD, ROAD, ROAD, ROAD, FIELDS, FIELDS, FIELDS, FIELDS, OTHER),

    // Tiles of The Tower, with the art of the classic edition. Each has a tower foundation, where players build the tower.
    // TileLinks keeps apart the two cities of the tile with the small city and the road over the city tube.
    TowerCastleWall(0, false, Set.of(TOWER), CASTLE, FIELDS, FIELDS, FIELDS, FIELDS, FIELDS, FIELDS, FIELDS, FIELDS),
    TowerCastleSides(0, false, Set.of(TOWER), CASTLE, FIELDS, FIELDS, CASTLE, FIELDS, FIELDS, FIELDS, OTHER, FIELDS),
    TowerCastleEdge(0, false, Set.of(TOWER), CASTLE, FIELDS, FIELDS, CASTLE, FIELDS, FIELDS, FIELDS, CASTLE, FIELDS),
    TowerCastleTwoCities(0, true, Set.of(TOWER, PRINTED_EMBLEM), CASTLE, CASTLE, CASTLE, CASTLE, CASTLE, FIELDS, FIELDS, CASTLE, CASTLE),
    TowerCastleCenterEntry(0, false, Set.of(TOWER), CASTLE, CASTLE, ROAD, CASTLE, CASTLE, FIELDS, FIELDS, CASTLE, CASTLE),
    TowerCastleEdgeRoad(0, false, Set.of(TOWER), CASTLE, ROAD, FIELDS, CASTLE, FIELDS, FIELDS, FIELDS, CASTLE, ROAD),
    TowerCastleWallEntry(0, false, Set.of(TOWER), CASTLE, FIELDS, ROAD, FIELDS, FIELDS, FIELDS, FIELDS, FIELDS, ROAD),
    TowerCastleSidesRoad(0, false, Set.of(TOWER), CASTLE, ROAD, CASTLE, ROAD, FIELDS, FIELDS, FIELDS, FIELDS, ROAD),
    TowerCastleTubeRoad(0, false, Set.of(TOWER), ROAD, CASTLE, ROAD, CASTLE, FIELDS, FIELDS, FIELDS, FIELDS, CASTLE),
    TowerField(0, false, Set.of(TOWER), FIELDS, FIELDS, FIELDS, FIELDS, FIELDS, FIELDS, FIELDS, FIELDS, FIELDS),
    TowerMonastery(0, false, Set.of(TOWER), FIELDS, FIELDS, FIELDS, FIELDS, FIELDS, FIELDS, FIELDS, FIELDS, MONASTERY),
    TowerCastleWallRoad(0, false, Set.of(TOWER), CASTLE, ROAD, FIELDS, ROAD, FIELDS, FIELDS, FIELDS, FIELDS, ROAD),
    TowerRoadCurve(0, false, Set.of(TOWER), FIELDS, FIELDS, ROAD, ROAD, FIELDS, FIELDS, FIELDS, FIELDS, ROAD),
    TowerCastleWallCurve(0, false, Set.of(TOWER), CASTLE, FIELDS, ROAD, ROAD, FIELDS, FIELDS, FIELDS, FIELDS, ROAD),
    TowerRoadJunctionSmall(0, false, Set.of(TOWER), ROAD, ROAD, FIELDS, ROAD, FIELDS, FIELDS, FIELDS, FIELDS, OTHER),
    TowerRoadJunctionLarge(0, false, Set.of(TOWER), ROAD, ROAD, ROAD, ROAD, FIELDS, FIELDS, FIELDS, FIELDS, OTHER),
    TowerRoadCurves(0, false, Set.of(TOWER), ROAD, ROAD, ROAD, ROAD, FIELDS, FIELDS, FIELDS, FIELDS, OTHER);

    private final TerrainType[] terrain;
    private final int amount;
    private final TileType look;
    private final Boolean emblem;
    private final Set<TileMark> marks;
    private final Goods goods;
    private final GridDirection goodsPosition;

    /**
     * Basic constructor for the terrain type, sets the terrain and the amount.
     * @param amount is the standard amount of tiles of this type in a stack.
     * @param terrain are the terrain types on the tiles of this tile type
     */
    TileType(int amount, TerrainType... terrain) {
        this.amount = amount;
        this.terrain = terrain;
        look = this;
        emblem = null;
        marks = Set.of();
        goods = null;
        goodsPosition = null;
    }

    /**
     * Constructor for a tile type with a fixed emblem and marks.
     * @param amount is the standard amount of tiles of this type in a stack.
     * @param emblem determines whether the tiles have an emblem, regardless of their terrain.
     * @param marks are the marks of the tiles, such as an inn.
     * @param terrain are the terrain types on the tiles of this tile type
     */
    TileType(int amount, boolean emblem, Set<TileMark> marks, TerrainType... terrain) {
        this.amount = amount;
        this.terrain = terrain;
        look = this;
        this.emblem = emblem;
        this.marks = marks;
        goods = null;
        goodsPosition = null;
    }

    /**
     * Constructor for a tile type with a city that shows goods, and no emblem.
     * @param amount is the standard amount of tiles of this type in a stack.
     * @param goods are the goods the city shows.
     * @param goodsPosition is a side of the city with the goods, when the tile is not rotated.
     * @param terrain are the terrain types on the tiles of this tile type
     */
    TileType(int amount, Goods goods, GridDirection goodsPosition, TerrainType... terrain) {
        this(amount, goods, goodsPosition, Set.of(), terrain);
    }

    /**
     * Constructor for a tile type with a city that shows goods, marks and no emblem.
     * @param amount is the standard amount of tiles of this type in a stack.
     * @param goods are the goods the city shows.
     * @param goodsPosition is a side of the city with the goods, when the tile is not rotated.
     * @param marks are the marks of the tiles.
     * @param terrain are the terrain types on the tiles of this tile type
     */
    TileType(int amount, Goods goods, GridDirection goodsPosition, Set<TileMark> marks, TerrainType... terrain) {
        this.amount = amount;
        this.terrain = terrain;
        look = this;
        emblem = false;
        this.marks = marks;
        this.goods = goods;
        this.goodsPosition = goodsPosition;
    }

    /**
     * Constructor for a variant that has the terrain and the images of another type but an explicit emblem.
     * @param amount is the standard amount of tiles of this type in a stack.
     * @param look is the tile type to copy terrain and images from.
     * @param emblem determines whether the tiles have an emblem, regardless of their terrain.
     */
    TileType(int amount, TileType look, boolean emblem) {
        this.amount = amount;
        this.terrain = look.terrain;
        this.look = look;
        this.emblem = emblem;
        this.marks = look.marks;
        goods = null;
        goodsPosition = null;
    }

    /**
     * Returns the goods that a city of this tile type shows.
     * @return the goods, or empty if no city of the tile shows goods.
     */
    public Optional<Goods> getGoods() {
        return Optional.ofNullable(goods);
    }

    /**
     * Returns a side of the city with the goods, when the tile is not rotated.
     * @return the side, or null if the tile shows no goods.
     */
    public GridDirection getGoodsPosition() {
        return goodsPosition;
    }

    /**
     * Getter for the standard amount of tiles of this type in a stack.
     * @return the amount of tiles.
     */
    public int getAmount() {
        return amount;
    }

    /**
     * Getter for the terrain types on the tiles of this tile type.
     * @return the terrain types of the tile.
     */
    public TerrainType[] getTerrain() {
        return terrain;
    }

    /**
     * Returns the name of the tile type whose image files show tiles of this type.
     * @return the name, which is the name of this type unless it is a variant of another type.
     */
    public String getImageName() {
        return look.name();
    }

    /**
     * Returns the emblem that is fixed for this tile type.
     * @return true or false if the type fixes the emblem, empty if the emblem is derived from the terrain.
     */
    public Optional<Boolean> getFixedEmblem() {
        return Optional.ofNullable(emblem);
    }

    /**
     * Checks if this tile type has a mark.
     * @param mark is the mark in question.
     * @return true if the tiles of this type carry the mark.
     */
    public boolean hasMark(TileMark mark) {
        return marks.contains(mark);
    }

    /**
     * Checks if this tile type only differs from another type by its emblem.
     * @return true if it is a variant.
     */
    public boolean isVariant() {
        return look != this;
    }

    /**
     * Checks if this tile type contains at least one tile position with the specified terrain.
     * @param type is the desired terrain type.
     * @return true if the tile has the terrain.
     */
    public boolean containsTerrain(TerrainType type) {
        return Arrays.stream(terrain).anyMatch(it -> it == type);
    }

    /**
     * Returns the tile type name in lower case in the language of the user.
     * @return the readable representation, such as "castle wall".
     */
    public String readableRepresentation() {
        String key = "tiletype." + name();
        if (Messages.has(key)) {
            return Messages.get(key);
        }
        return toString().replaceAll("([^_])([A-Z])", "$1 $2").toLowerCase(Locale.UK);
    }

    /**
     * Returns a list of all valid tile types.
     * @return all tile types except {@link TileType#Null}.
     */
    public static List<TileType> validTiles() {
        return Arrays.stream(values()).filter(it -> it != Null).toList();
    }

    /**
     * Returns a list of all valid tiles that are available in game.
     * @return the list of enabled tiles.
     */
    public static List<TileType> enabledTiles() {
        return Arrays.stream(values()).filter(it -> it != Null && it.getAmount() > 0).toList();
    }

    /**
     * Returns the tile types a player can set a quantity for: the enabled tiles, the emblem variants and the tiles of
     * expansions.
     * @return the list of selectable tiles.
     */
    public static List<TileType> selectableTiles() {
        Set<TileType> expansionTiles = Expansion.allTiles();
        return Arrays.stream(values()).filter(it -> it != Null && (it.getAmount() > 0 || it.isVariant() || expansionTiles.contains(it))).toList();
    }

}
