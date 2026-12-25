package carcassonne.model.tile;

import static carcassonne.model.grid.GridDirection.CENTER;
import static carcassonne.model.grid.GridDirection.EAST;
import static carcassonne.model.grid.GridDirection.NORTH;
import static carcassonne.model.grid.GridDirection.NORTH_EAST;
import static carcassonne.model.grid.GridDirection.NORTH_WEST;
import static carcassonne.model.grid.GridDirection.SOUTH;
import static carcassonne.model.grid.GridDirection.SOUTH_EAST;
import static carcassonne.model.grid.GridDirection.SOUTH_WEST;
import static carcassonne.model.grid.GridDirection.WEST;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import carcassonne.model.grid.GridDirection;

/**
 * What the nine terrain positions of a tile type cannot say on their own. The positions of a tile are connected when
 * they have the same terrain next to each other or around the middle. That is wrong where a road crosses a city on a
 * bridge, where two cities share the middle, or where a field is cut off from its neighbors by a road. For these tile
 * types the connections are listed here. Positions in different groups are never connected, positions in one group
 * always. Positions that are in no group keep the connections the terrain gives them.
 * @author Timur Saglam
 */
public final class TileLinks {
    private static final Map<TileType, List<Set<GridDirection>>> GROUPS = new EnumMap<>(TileType.class);
    private static final Map<TileType, GridDirection> EMBLEMS = new EnumMap<>(TileType.class);

    static {
        // Inns and Cathedrals: the road curves have a small field inside each bend. The pennant is on the large city only.
        GROUPS.put(TileType.RoadCurves,
                List.of(Set.of(NORTH, WEST), Set.of(EAST, SOUTH), Set.of(NORTH_EAST, SOUTH_WEST), Set.of(SOUTH_EAST), Set.of(NORTH_WEST)));
        EMBLEMS.put(TileType.CastleEdgeAndSide, NORTH);

        // Abbey and Mayor: a city on a bridge over another city, and a road that runs through a city.
        GROUPS.put(TileType.CastleBridgeSidePennant, List.of(Set.of(NORTH), Set.of(WEST, EAST, CENTER)));
        EMBLEMS.put(TileType.CastleBridgeSidePennant, NORTH);
        GROUPS.put(TileType.CastleBridgeQuadPennant, List.of(Set.of(NORTH, SOUTH), Set.of(WEST, EAST, CENTER)));
        EMBLEMS.put(TileType.CastleBridgeQuadPennant, NORTH);
        GROUPS.put(TileType.CastleTubeGatesPennant, List.of(Set.of(NORTH, SOUTH), Set.of(SOUTH_EAST, SOUTH_WEST)));

        // Traders and Builders: the small city under the city tube has a field between them, and the roads cross on a bridge.
        GROUPS.put(TileType.CastleTubeBaseCloth, List.of(Set.of(WEST, EAST, CENTER), Set.of(SOUTH), Set.of(SOUTH_EAST, SOUTH_WEST)));
        GROUPS.put(TileType.CastleTubeBaseWine, List.of(Set.of(WEST, EAST, CENTER), Set.of(SOUTH), Set.of(SOUTH_EAST, SOUTH_WEST)));
        GROUPS.put(TileType.RoadCrossing, List.of(Set.of(NORTH, SOUTH), Set.of(EAST, WEST)));

        // The River: the field between the road curve and the river curve runs across the middle of the tile.
        GROUPS.put(TileType.RiverRoadCurve, List.of(Set.of(NORTH_WEST, SOUTH_EAST)));

        // The Gold Mines: roads that bend or cross by the monastery, a road over a city tube, and the road curves of Inns and
        // Cathedrals again.
        GROUPS.put(TileType.GoldMonasteryCurve, List.of(Set.of(EAST, SOUTH)));
        GROUPS.put(TileType.GoldMonasteryCastleRoad, List.of(Set.of(EAST, SOUTH), Set.of(NORTH_EAST, SOUTH_WEST)));
        GROUPS.put(TileType.GoldMonasteryRoads, List.of(Set.of(NORTH, EAST), Set.of(SOUTH, WEST), Set.of(NORTH_WEST, SOUTH_EAST)));
        GROUPS.put(TileType.GoldRoadCurves, GROUPS.get(TileType.RoadCurves));
        GROUPS.put(TileType.GoldCastleTubeRoads, List.of(Set.of(NORTH, SOUTH)));
        GROUPS.put(TileType.GoldRoadCrossing, GROUPS.get(TileType.RoadCrossing));

        // The Tower: the city with the pennant and the small city share no side, the field between them is one field, and the
        // road runs over the city tube.
        GROUPS.put(TileType.TowerCastleTwoCities,
                List.of(Set.of(NORTH, EAST, WEST, NORTH_EAST, NORTH_WEST, CENTER), Set.of(SOUTH), Set.of(SOUTH_EAST, SOUTH_WEST)));
        EMBLEMS.put(TileType.TowerCastleTwoCities, NORTH);
        GROUPS.put(TileType.TowerCastleTubeRoad, List.of(Set.of(NORTH, SOUTH)));
        GROUPS.put(TileType.TowerRoadCurves, GROUPS.get(TileType.RoadCurves));
    }

    private TileLinks() {
        // utility class
    }

    /**
     * Returns the groups of connected positions of a tile type, when it is not rotated.
     * @param type is the tile type.
     * @return the groups, which are empty if the terrain alone gives the connections.
     */
    public static List<Set<GridDirection>> groupsOf(TileType type) {
        return GROUPS.getOrDefault(type, List.of());
    }

    /**
     * Returns the position of the city that has the emblem, for a tile type with several cities and one emblem.
     * @param type is the tile type.
     * @return a position of that city when the tile is not rotated, or null if the emblem belongs to every city of the
     * tile.
     */
    public static GridDirection emblemPositionOf(TileType type) {
        return EMBLEMS.get(type);
    }
}
