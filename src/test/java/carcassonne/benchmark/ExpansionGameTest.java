package carcassonne.benchmark;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Plays complete computer games with the official tile set and the expansions.
 */
class ExpansionGameTest {
    private static final int GAMES = 3;

    @Test
    @DisplayName("Computer players finish games with the river")
    void testGamesWithRiver() {
        play("official_river");
    }

    @Test
    @DisplayName("Computer players finish games with Abbey and Mayor")
    void testGamesWithAbbeyAndMayor() {
        play("official_abbey_mayor");
    }

    @Test
    @DisplayName("Computer players finish games with all expansions")
    void testGamesWithAllExpansions() {
        play("official_all");
    }

    private void play(String preset) {
        List<Contestant> table = List.of(Contestants.get("hard"), Contestants.get("moderate"));
        BenchmarkConfig config = new BenchmarkConfig(table, GAMES, 45, 27, 1, 1, 3L, Path.of("target/benchmark-test")).validated();
        for (int game = 0; game < GAMES; game++) {
            GameResult result = SimulatedGame.play(config, game, preset);
            assertTrue(result.isSuccessful(), preset + " game " + game + " failed: " + result.error());
            assertTrue(result.tilesPlaced() > 30, preset + " game " + game + " placed only " + result.tilesPlaced() + " tiles");
        }
    }
}
