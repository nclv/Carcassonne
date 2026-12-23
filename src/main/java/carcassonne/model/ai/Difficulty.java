package carcassonne.model.ai;

import carcassonne.util.Messages;

/**
 * Difficulty levels of an AI player.
 * @author Timur Saglam
 */
public enum Difficulty {
    EASY("difficulty.easy", 12, 2),
    MODERATE("difficulty.moderate", 12, 1),
    HARD("difficulty.hard", 6, 1);

    private final String nameKey;
    private final double requiredFieldValue;
    private final int numberOfTopMoves;

    /**
     * Creates a difficulty level.
     * @param nameKey is the key of the readable name of the level in {@link Messages}.
     * @param requiredFieldValue is the field value a farmer needs early in the game, which drops to zero towards the end.
     * @param numberOfTopMoves is the number of top moves among which the AI picks its move at random.
     */
    Difficulty(String nameKey, double requiredFieldValue, int numberOfTopMoves) {
        this.nameKey = nameKey;
        this.requiredFieldValue = requiredFieldValue;
        this.numberOfTopMoves = numberOfTopMoves;
    }

    /**
     * Getter for the field value a farmer needs early in the game.
     * @return the required field value.
     */
    double getRequiredFieldValue() {
        return requiredFieldValue;
    }

    /**
     * Getter for the number of top moves among which the AI picks its move at random.
     * @return the number of top moves.
     */
    int getNumberOfTopMoves() {
        return numberOfTopMoves;
    }

    @Override
    public String toString() {
        return Messages.get(nameKey);
    }
}
