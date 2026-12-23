package carcassonne.benchmark;

import java.util.Random;

import carcassonne.model.ai.ArtificialIntelligence;
import carcassonne.settings.GameSettings;

/**
 * A named AI strategy that can take part in a benchmark. The factory is called once per game and seat, so contestants
 * never share mutable AI state between games or seats.
 * @param name is the unique, case-insensitive name used on the command line and in reports.
 * @param factory creates the AI for one seat of one game.
 */
public record Contestant(String name, Factory factory) {

    /**
     * Creates the AI of a seat. The factory may configure the settings of its seat, for example the difficulty.
     */
    @FunctionalInterface
    public interface Factory {

        /**
         * Creates the AI for one seat.
         * @param settings are the settings of the game that is about to start.
         * @param seat is the player number the AI controls.
         * @param random is a random source seeded from the benchmark seed, game index and seat.
         * @return the AI.
         */
        ArtificialIntelligence create(GameSettings settings, int seat, Random random);
    }

    /**
     * Creates the AI of one seat.
     * @param settings are the settings of the game that is about to start.
     * @param seat is the player number the AI controls.
     * @param random is a random source seeded from the benchmark seed, game index and seat.
     * @return the AI.
     */
    public ArtificialIntelligence create(GameSettings settings, int seat, Random random) {
        return factory.create(settings, seat, random);
    }

    @Override
    public String toString() {
        return name;
    }
}
