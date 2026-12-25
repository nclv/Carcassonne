package carcassonne.model;

/**
 * A meeple that a tower captured and a player holds. It belongs to its owner, who gets it back by an exchange or by
 * paying ransom.
 * @param owner is the player the meeple belongs to.
 * @param kind is the kind of the meeple.
 */
public record Prisoner(Player owner, MeepleKind kind) {

    /**
     * Returns how much the owner values the meeple, for choosing which prisoner to take back.
     * @return 3 for the large meeple, 2 for the mayor and the wagon, otherwise 1.
     */
    public int value() {
        return switch (kind) {
            case LARGE -> 3;
            case MAYOR, WAGON -> 2;
            default -> 1;
        };
    }
}
