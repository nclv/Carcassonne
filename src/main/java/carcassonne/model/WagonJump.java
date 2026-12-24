package carcassonne.model;

/**
 * A wagon that was returned because its feature was scored and that its owner may move to another feature next to it.
 * @param owner is the owner of the wagon.
 * @param x is the x coordinate of the tile the wagon stood on.
 * @param y is the y coordinate of the tile the wagon stood on.
 */
public record WagonJump(Player owner, int x, int y) {
}
