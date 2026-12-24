package carcassonne.model.grid;

/**
 * A feature a wagon can move to: a position on a placed tile.
 * @param x is the x coordinate of the tile.
 * @param y is the y coordinate of the tile.
 * @param position is the position of the feature on the tile.
 */
public record WagonTarget(int x, int y, GridDirection position) {
}
