package carcassonne.model;

import carcassonne.model.grid.GridDirection;
import carcassonne.model.grid.GridSpot;
import carcassonne.model.terrain.TerrainType;

/**
 * Meeples are the token that a player places on the grid.
 * @author Timur Saglam
 */
public class Meeple {
    private GridSpot location;
    private final Player owner;
    private final MeepleKind kind;
    private GridDirection position;

    /**
     * Basic constructor for a standard meeple.
     * @param owner is the owner of the meeple.
     */
    public Meeple(Player owner) {
        this(owner, MeepleKind.STANDARD);
    }

    /**
     * Constructor for a standard or large meeple.
     * @param owner is the owner of the meeple.
     * @param large is true for the large meeple, which counts as two standard meeples.
     */
    public Meeple(Player owner, boolean large) {
        this(owner, large ? MeepleKind.LARGE : MeepleKind.STANDARD);
    }

    /**
     * Constructor for a meeple of any kind.
     * @param owner is the owner of the meeple.
     * @param kind is the kind of the meeple.
     */
    public Meeple(Player owner, MeepleKind kind) {
        this.owner = owner;
        this.kind = kind;
    }

    /**
     * Getter for the kind of the meeple.
     * @return the kind.
     */
    public MeepleKind getKind() {
        return kind;
    }

    /**
     * Checks whether this is the large meeple.
     * @return true if it is.
     */
    public boolean isLarge() {
        return kind == MeepleKind.LARGE;
    }

    /**
     * Checks whether this is the mayor.
     * @return true if it is.
     */
    public boolean isMayor() {
        return kind == MeepleKind.MAYOR;
    }

    /**
     * Returns the strength of the meeple when the majority of a feature is determined. The strength of the mayor is the
     * number of emblems of its castle, which only the castle knows, so this is the part that does not depend on it.
     * @return 2 for the large meeple, 0 for the mayor and the barn, otherwise 1.
     */
    public int getStrength() {
        return switch (kind) {
            case LARGE -> 2;
            case MAYOR, BARN -> 0;
            default -> 1;
        };
    }

    /**
     * Getter for the placement location.
     * @return the tile where the meeple is placed.
     */
    public GridSpot getLocation() {
        return location;
    }

    /**
     * Getter for the player that owns the meeple.
     * @return the owner.
     */
    public Player getOwner() {
        return owner;
    }

    /**
     * Getter for the placement position.
     * @return the position on the tile where the meeple is placed.
     */
    public GridDirection getPosition() {
        return position;
    }

    /**
     * Returns the type of the meeple, meaning on which terrain the meeple is placed on.
     * @return the terrain or OTHER if it is not placed.
     */
    public TerrainType getType() {
        if (isPlaced()) {
            return location.getTile().getTerrain(position);
        }
        return TerrainType.OTHER;
    }

    /**
     * Indicates whether the meeple is placed or not.
     * @return true if placed.
     */
    public boolean isPlaced() {
        return location != null;
    }

    /**
     * Collects meeple from tile.
     */
    public void removePlacement() {
        if (location != null) {
            owner.returnMeeple(this); // return me.
            location = null; // mark as unplaced.
        }
    }

    /**
     * Sets the placement location, which is the tile where the meeple is placed.
     * @param placementLocation is the placement location.
     */
    public void setLocation(GridSpot placementLocation) {
        location = placementLocation;
    }

    /**
     * Sets the placement position, which is the position on the tile where the meeple is placed.
     * @param placementPosition is the placement position.
     */
    public void setPosition(GridDirection placementPosition) {
        position = placementPosition;
    }

    @Override
    public String toString() {
        String placement = "";
        String type = "Unplaced ";
        if (isPlaced()) {
            type = location.getTile().getTerrain(position).toReadableString();
            placement = "placed on (" + location.getX() + "|" + location.getY() + ")" + " at " + position + " ";
        }
        return type + getClass().getSimpleName() + " by Player " + owner.getNumber() + " " + placement;
    }
}
