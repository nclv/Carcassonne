package carcassonne.model.tile;

import java.util.EnumMap;
import java.util.Map;

/**
 * Where the foundation of a tower is printed on the tiles of The Tower, so a view can draw the floors on it. The places
 * are the ones of the classic edition, as a share of the tile from its upper left corner, for the tile without
 * rotation.
 */
public final class TowerFoundation {
    private static final Share DEFAULT = new Share(0.545, 0.455);
    private static final Map<TileType, Share> SHARES = new EnumMap<>(TileType.class);

    static {
        SHARES.put(TileType.TowerCastleWall, new Share(0.710, 0.665));
        SHARES.put(TileType.TowerCastleSides, new Share(0.710, 0.665));
        SHARES.put(TileType.TowerCastleEdge, new Share(0.745, 0.725));
        SHARES.put(TileType.TowerMonastery, new Share(0.745, 0.225));
        SHARES.put(TileType.TowerRoadCurves, new Share(0.745, 0.225));
        SHARES.put(TileType.TowerCastleCenterEntry, new Share(0.745, 0.225));
        SHARES.put(TileType.TowerCastleSidesRoad, new Share(0.795, 0.205));
        SHARES.put(TileType.TowerCastleTubeRoad, new Share(0.255, 0.255));
        SHARES.put(TileType.TowerCastleEdgeRoad, new Share(0.285, 0.225));
        SHARES.put(TileType.TowerCastleTwoCities, new Share(0.285, 0.225));
        SHARES.put(TileType.TowerCastleWallCurve, new Share(0.745, 0.525));
        SHARES.put(TileType.TowerCastleWallRoad, new Share(0.485, 0.735));
        SHARES.put(TileType.TowerCastleWallEntry, new Share(0.415, 0.415));
        SHARES.put(TileType.TowerRoadJunctionLarge, new Share(0.535, 0.485));
        SHARES.put(TileType.TowerRoadJunctionSmall, new Share(0.515, 0.495));
    }

    /**
     * A place on a tile.
     * @param x is the distance from the left edge, as a share of the tile width.
     * @param y is the distance from the top edge, as a share of the tile height.
     */
    public record Share(double x, double y) {
    }

    private TowerFoundation() {
        // private constructor ensures non-instantiability!
    }

    /**
     * Returns the place of the foundation on a tile as it lies on the grid.
     * @param type is the type of the tile.
     * @param rotation is the rotation of the tile, which turns the foundation with the tile.
     * @return the place of the foundation, which is in the middle of the tile for a type without a foundation.
     */
    public static Share of(TileType type, TileRotation rotation) {
        Share share = type.hasMark(TileMark.TOWER) ? SHARES.getOrDefault(type, DEFAULT) : new Share(0.5, 0.5);
        double x = share.x();
        double y = share.y();
        for (int turn = 0; turn < rotation.ordinal(); turn++) { // a quarter turn clockwise on a screen, where y points down
            double turnedX = 1 - y;
            y = x;
            x = turnedX;
        }
        return new Share(x, y);
    }
}
