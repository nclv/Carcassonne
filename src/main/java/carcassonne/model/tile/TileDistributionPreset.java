package carcassonne.model.tile;

import carcassonne.model.terrain.TerrainType;
import carcassonne.util.Messages;

/**
 * Defines preset configurations for tile distributions.
 * @author Timur Saglam
 */
public enum TileDistributionPreset {

    // The 72 tiles of the base game; the start tile of the grid is the fourth wall tile with a road, so the stack has 71.
    OFFICIAL("preset.official", it -> {
        for (TileType type : TileType.validTiles()) {
            it.setQuantity(type, 0);
        }
        it.setQuantity(TileType.Monastery, 4);
        it.setQuantity(TileType.MonasteryRoad, 2);
        it.setQuantity(TileType.CastleCenter, 1);
        it.setQuantity(TileType.CastleCenterEntry, 2); // with emblem
        it.setQuantity(TileType.CastleCenterEntryPlain, 1);
        it.setQuantity(TileType.CastleCenterSide, 1); // with emblem
        it.setQuantity(TileType.CastleCenterSidePlain, 3);
        it.setQuantity(TileType.CastleTube, 1);
        it.setQuantity(TileType.CastleTubePennant, 2);
        it.setQuantity(TileType.CastleEdge, 3);
        it.setQuantity(TileType.CastleEdgePennant, 2);
        it.setQuantity(TileType.CastleEdgeRoad, 3);
        it.setQuantity(TileType.CastleEdgeRoadPennant, 2);
        it.setQuantity(TileType.CastleSides, 3);
        it.setQuantity(TileType.CastleSidesEdge, 2);
        it.setQuantity(TileType.CastleWall, 5);
        it.setQuantity(TileType.CastleWallRoad, 3);
        it.setQuantity(TileType.CastleWallCurveLeft, 3);
        it.setQuantity(TileType.CastleWallCurveRight, 3);
        it.setQuantity(TileType.CastleWallJunction, 3);
        it.setQuantity(TileType.Road, 8);
        it.setQuantity(TileType.RoadCurve, 9);
        it.setQuantity(TileType.RoadJunctionSmall, 4);
        it.setQuantity(TileType.RoadJunctionLarge, 1);
    }),

    OFFICIAL_INNS_CATHEDRALS("preset.officialInnsCathedrals", it -> {
        OFFICIAL.applyTo(it);
        Expansion.INNS_AND_CATHEDRALS.addTo(it);
    }),

    OFFICIAL_RIVER("preset.officialRiver", it -> {
        OFFICIAL.applyTo(it);
        Expansion.RIVER.addTo(it);
    }),

    OFFICIAL_ABBEY_MAYOR("preset.officialAbbeyMayor", it -> {
        OFFICIAL.applyTo(it);
        Expansion.ABBEY_AND_MAYOR.addTo(it);
    }),

    OFFICIAL_TRADERS_BUILDERS("preset.officialTradersBuilders", it -> {
        OFFICIAL.applyTo(it);
        Expansion.TRADERS_AND_BUILDERS.addTo(it);
    }),

    OFFICIAL_GOLD_MINES("preset.officialGoldMines", it -> {
        OFFICIAL.applyTo(it);
        Expansion.GOLD_MINES.addTo(it);
    }),

    OFFICIAL_TOWER("preset.officialTower", it -> {
        OFFICIAL.applyTo(it);
        Expansion.TOWER.addTo(it);
    }),

    OFFICIAL_ALL("preset.officialAll", it -> {
        OFFICIAL.applyTo(it);
        for (Expansion expansion : Expansion.values()) {
            expansion.addTo(it);
        }
    }),

    AUTHORS_CHOICE("preset.authorsChoice", it -> {
        // No change required from the default
    }),

    ORIGINAL("preset.original", it -> {
        // No homebrew/expansion tiles:
        it.setQuantity(TileType.CastleMini, 0);
        it.setQuantity(TileType.MonasteryRoad, 0);
        it.setQuantity(TileType.RoadCrossSmall, 0);
        it.setQuantity(TileType.RoadEnd, 0);
        it.setQuantity(TileType.CastleSidesQuad, 0);
        it.setQuantity(TileType.CastleWallEntry, 0);
        it.setQuantity(TileType.CastleWallEntryLeft, 0);
        it.setQuantity(TileType.CastleWallEntryRight, 0);
        it.setQuantity(TileType.CastleCenterSides, 0);
        it.setQuantity(TileType.CastleTubeEntries, 0);
        it.setQuantity(TileType.CastleTubeEntry, 0);
        it.setQuantity(TileType.CastleSidesEdgeRoad, 0);
        it.setQuantity(TileType.CastleSidesRoad, 0);
        it.setQuantity(TileType.MonasteryJunction, 0);

        // Set normal amounts for original tiles:
        it.setQuantity(TileType.CastleTube, 3);
        it.setQuantity(TileType.Road, 8);
        it.setQuantity(TileType.RoadCurve, 9);
        it.setQuantity(TileType.RoadJunctionSmall, 4);
    }),

    CASTLE_HEAVY("preset.castleHeavy", it -> {
        for (TileType type : TileType.enabledTiles()) {
            if (type.containsTerrain(TerrainType.CASTLE)) {
                it.setQuantity(type, type.getAmount() * 2); // double all castle tiles
            }
        }
    }),

    LAND_OF_CATHEDRALS("preset.landOfCathedrals", it -> {
        // first, increase castle tiles by one:
        for (TileType type : TileType.enabledTiles()) {
            if (type.containsTerrain(TerrainType.CASTLE)) {
                it.setQuantity(type, type.getAmount() + 1);
            }
        }

        // ensure many cathedrals but no other monasteries:
        it.setQuantity(TileType.MonasteryCastle, 11);
        it.setQuantity(TileType.Monastery, 0);
        it.setQuantity(TileType.MonasteryRoad, 0);
        it.setQuantity(TileType.MonasteryJunction, 0);

        // to make up for the lack of field connecting tiles, ensure many mini castles:
        it.setQuantity(TileType.CastleMini, 5);
    }),

    NO_ROADS("preset.noRoads", it -> {
        for (TileType type : TileType.enabledTiles()) {
            if (type.containsTerrain(TerrainType.ROAD)) {
                it.setQuantity(type, 0);
            }
        }
    }),

    NO_MONASTERIES("preset.noMonasteries", it -> {
        it.setQuantity(TileType.Monastery, 0);
        it.setQuantity(TileType.MonasteryRoad, 0);
        it.setQuantity(TileType.MonasteryCastle, 0);
        it.setQuantity(TileType.MonasteryJunction, 0);
    });

    private final String nameKey;
    private final PresetApplier applier;

    /**
     * Creates a preset for a tile distribution.
     * @param nameKey is the key of the name of the distribution in {@link Messages}.
     * @param applier is the function that adapts tile quantities of a given default distribution.
     * @see TileDistribution
     */
    TileDistributionPreset(String nameKey, PresetApplier applier) {
        this.nameKey = nameKey;
        this.applier = applier;
    }

    /**
     * Applies this preset to the given distribution.
     * @param distribution the distribution to modify.
     */
    public void applyTo(TileDistribution distribution) {
        distribution.reset();
        applier.apply(distribution);
    }

    /**
     * @return the name of the distribution.
     */
    public String getName() {
        return Messages.get(nameKey);
    }

    @Override
    public String toString() {
        return getName();
    }

    @FunctionalInterface
    private interface PresetApplier {
        void apply(TileDistribution distribution);
    }
}