package carcassonne.model.tile;

/**
 * Marks of a tile type that are not part of its terrain.
 * @author Timur Saglam
 */
public enum TileMark {
    /** The road of the tile passes an inn. */
    INN,
    /** The castle of the tile is a cathedral. */
    CATHEDRAL,
    /** The tile image shows the emblem already, so it is not painted over the image. */
    PRINTED_EMBLEM,
    /**
     * Every castle of the tile has a gate or a short road, so the fields next to it do not continue past the castle.
     */
    CASTLE_ENTRIES,
    /** The tile has two emblems, so its castle is worth four points more instead of two. */
    DOUBLE_EMBLEM,
    /** The tile of The Gold Mines: the player who places it puts two gold ingots on tiles. */
    GOLD,
    /** The tile of The Tower: it has a foundation where players build a tower. */
    TOWER
}
