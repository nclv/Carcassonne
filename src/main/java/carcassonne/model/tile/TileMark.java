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
    PRINTED_EMBLEM
}
