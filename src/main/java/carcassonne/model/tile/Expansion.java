package carcassonne.model.tile;

import java.util.Map;
import java.util.Set;
import java.util.function.ToIntFunction;
import java.util.stream.Collectors;

import carcassonne.util.Messages;

/**
 * An expansion adds tiles to the game. Selecting it adds its tiles to the tile distribution.
 * @author Timur Saglam
 */
public enum Expansion {
    // All 18 printed tiles. The crossing with two castles leaves out the short roads to the castles, which do not score in
    // the second edition.
    INNS_AND_CATHEDRALS(
            "expansion.innsAndCathedrals",
            Map.ofEntries(Map.entry(TileType.CathedralCenter, 2), Map.entry(TileType.MonasteryRoadPair, 1), Map.entry(TileType.CastleSidesQuad, 1),
                    Map.entry(TileType.CastleTriple, 1), Map.entry(TileType.CastleEdgeAndSide, 1), Map.entry(TileType.CastleWedge, 1),
                    Map.entry(TileType.CastleWallEntry, 1), Map.entry(TileType.CastleEdgeEntry, 1), Map.entry(TileType.CastleTubeEntriesPennant, 1),
                    Map.entry(TileType.CastleEdgeEntryInn, 1), Map.entry(TileType.CastleWallCurveInn, 1),
                    Map.entry(TileType.CastleEdgeRoadInnPennant, 1), Map.entry(TileType.RoadJunctionSmallInn, 1), Map.entry(TileType.RoadInn, 1),
                    Map.entry(TileType.RoadCurveInn, 1), Map.entry(TileType.CastleCrossing, 1), Map.entry(TileType.RoadCurves, 1))),
    // The wall tile with a road, which starts a game without the river, goes onto the stack because the spring starts
    // instead.
    RIVER(
            "expansion.river",
            Map.ofEntries(Map.entry(TileType.RiverSpring, 1), Map.entry(TileType.RiverLake, 1), Map.entry(TileType.RiverCastles, 1),
                    Map.entry(TileType.RiverCastleRoad, 1), Map.entry(TileType.RiverMonasteryRoad, 1), Map.entry(TileType.RiverRoadCross, 1),
                    Map.entry(TileType.RiverStraight, 2), Map.entry(TileType.RiverCastleCurve, 1), Map.entry(TileType.RiverRoadCurve, 1),
                    Map.entry(TileType.RiverCurve, 2), Map.entry(TileType.CastleWallRoad, 1))),
    // The abbey is not a stack tile: its quantity switches on the abbey, the mayor, the barn and the wagon of every player.
    ABBEY_AND_MAYOR(
            "expansion.abbeyAndMayor",
            Map.ofEntries(Map.entry(TileType.Abbey, 1), Map.entry(TileType.MonasteryCrossroads, 1), Map.entry(TileType.RoadFarmhouse, 1),
                    Map.entry(TileType.CastleGateRoadLeft, 1), Map.entry(TileType.CastleGateCurveLeft, 1),
                    Map.entry(TileType.CastleGateCurveRight, 1), Map.entry(TileType.RoadRoundabout, 1), Map.entry(TileType.CastleCornerRoadEnds, 1),
                    Map.entry(TileType.CastleTubeGatesPennant, 1), Map.entry(TileType.CastleArmsPennant, 1),
                    Map.entry(TileType.CastleDoublePennant, 1), Map.entry(TileType.CastleBridgeSidePennant, 1),
                    Map.entry(TileType.CastleBridgeQuadPennant, 1))),
    // The 24 tiles of the classic edition, without the river tile of the third edition. Goods are wine, grain and cloth.
    TRADERS_AND_BUILDERS(
            "expansion.tradersAndBuilders",
            Map.ofEntries(Map.entry(TileType.CastleEdgeGrain, 1), Map.entry(TileType.CastleEdgeWine, 1), Map.entry(TileType.CastleTubeBaseCloth, 1),
                    Map.entry(TileType.CastleTubeBaseWine, 1), Map.entry(TileType.CastleCenterSideGrain, 1), Map.entry(TileType.CastleThreeCloth, 1),
                    Map.entry(TileType.CastleEdgeRoadsCloth, 1), Map.entry(TileType.CastleEdgeRoadsWine, 1),
                    Map.entry(TileType.CastleEdgeBaseRoadCloth, 1), Map.entry(TileType.CastleEdgeBaseRoadGrain, 1),
                    Map.entry(TileType.CastleEdgeEntryCloth, 1), Map.entry(TileType.CastleEdgeEntryWine, 1),
                    Map.entry(TileType.CastleCenterEntryWine, 1), Map.entry(TileType.CastleCornersWine, 1), Map.entry(TileType.CastleTubeWine, 1),
                    Map.entry(TileType.CastleWallRoadEnd, 1), Map.entry(TileType.CastleTubeEntryGrain, 1), Map.entry(TileType.CastleTubeEntryWine, 1),
                    Map.entry(TileType.CastleTubeRoadsWine, 1), Map.entry(TileType.MonasteryRoadsThree, 1),
                    Map.entry(TileType.CastleEdgeRoadGrain, 1), Map.entry(TileType.CastleEdgeRoadGrainAlt, 1),
                    Map.entry(TileType.CastleWallRoadsEnd, 1), Map.entry(TileType.RoadCrossing, 1))),
    // The eight tiles with a gold symbol. The gold ingots are not tiles: every gold tile makes the player place two.
    GOLD_MINES(
            "expansion.goldMines",
            Map.ofEntries(Map.entry(TileType.GoldMonasteryCurve, 1), Map.entry(TileType.GoldMonasteryCastle, 1),
                    Map.entry(TileType.GoldMonasteryCastleRoad, 1), Map.entry(TileType.GoldMonasteryRoads, 1), Map.entry(TileType.GoldRoadCurves, 1),
                    Map.entry(TileType.GoldCastleEdgeRoad, 1), Map.entry(TileType.GoldCastleTubeRoads, 1), Map.entry(TileType.GoldRoadCrossing, 1))),
    // The 18 tiles with a tower foundation. The tower floors are not tiles: every player gets some, by the number of
    // players.
    TOWER(
            "expansion.tower",
            Map.ofEntries(Map.entry(TileType.TowerCastleWall, 2), Map.entry(TileType.TowerCastleSides, 1), Map.entry(TileType.TowerCastleEdge, 1),
                    Map.entry(TileType.TowerCastleTwoCities, 1), Map.entry(TileType.TowerCastleCenterEntry, 1),
                    Map.entry(TileType.TowerCastleEdgeRoad, 1), Map.entry(TileType.TowerCastleWallEntry, 1),
                    Map.entry(TileType.TowerCastleSidesRoad, 1), Map.entry(TileType.TowerCastleTubeRoad, 1), Map.entry(TileType.TowerField, 1),
                    Map.entry(TileType.TowerMonastery, 1), Map.entry(TileType.TowerCastleWallRoad, 1), Map.entry(TileType.TowerRoadCurve, 1),
                    Map.entry(TileType.TowerCastleWallCurve, 1), Map.entry(TileType.TowerRoadJunctionSmall, 1),
                    Map.entry(TileType.TowerRoadJunctionLarge, 1), Map.entry(TileType.TowerRoadCurves, 1)));

    private final String nameKey;
    private final Map<TileType, Integer> tiles;

    Expansion(String nameKey, Map<TileType, Integer> tiles) {
        this.nameKey = nameKey;
        this.tiles = tiles;
    }

    /**
     * Returns the name of the expansion in the language of the user.
     * @return the name.
     */
    public String getName() {
        return Messages.get(nameKey);
    }

    /**
     * Returns what a player should know about the rules and tiles of the expansion, such as the edition they follow.
     * @return the description in the language of the user.
     */
    public String getTip() {
        return Messages.get(nameKey + ".tip");
    }

    /**
     * Returns the tiles of the expansion.
     * @return the tile types and how many tiles of each type the expansion has.
     */
    public Map<TileType, Integer> getTiles() {
        return tiles;
    }

    /**
     * Adds the tiles of the expansion to a distribution.
     * @param distribution is the distribution to change.
     */
    public void addTo(TileDistribution distribution) {
        tiles.forEach((type, count) -> distribution.setQuantity(type, distribution.getQuantity(type) + count));
    }

    /**
     * Removes the tiles of the expansion from a distribution, down to zero.
     * @param distribution is the distribution to change.
     */
    public void removeFrom(TileDistribution distribution) {
        tiles.forEach((type, count) -> distribution.setQuantity(type, Math.max(0, distribution.getQuantity(type) - count)));
    }

    /**
     * Checks whether the tiles that only this expansion adds are present in a distribution. The expansion has tile types of
     * the base set too, so these are not considered.
     * @param quantity gives the quantity of a tile type.
     * @return true if every tile type that is not in the default stack has at least the expansion's amount.
     */
    public boolean isIncludedIn(ToIntFunction<TileType> quantity) {
        return tiles.entrySet().stream().filter(it -> it.getKey().getAmount() == 0).allMatch(it -> quantity.applyAsInt(it.getKey()) >= it.getValue());
    }

    /**
     * Returns the tile types of all expansions.
     * @return the tile types.
     */
    public static Set<TileType> allTiles() {
        return Set.of(values()).stream().flatMap(it -> it.tiles.keySet().stream()).collect(Collectors.toSet());
    }
}
