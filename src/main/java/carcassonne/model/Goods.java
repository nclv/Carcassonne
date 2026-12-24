package carcassonne.model;

/**
 * The goods of Traders and Builders. A player who completes a city that shows goods takes one token per symbol, and at
 * the end of the game the player with the most tokens of a kind scores for it.
 */
public enum Goods {
    /** The wine barrels of the classic edition, called chickens in the third edition. */
    WINE(9),
    /** The grain sacks. */
    GRAIN(6),
    /** The cloth rolls. */
    CLOTH(5);

    private final int supply;

    Goods(int supply) {
        this.supply = supply;
    }

    /**
     * Returns the number of tokens of this kind that the game has.
     * @return the size of the supply.
     */
    public int getSupply() {
        return supply;
    }
}
