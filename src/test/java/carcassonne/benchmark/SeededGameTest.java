package carcassonne.benchmark;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.stream.IntStream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Checks that a benchmark seed reproduces games, which is what makes runs repeatable and AI changes comparable.
 */
class SeededGameTest {
    private static final int GAMES = 4;
    private static final int GRID = 9;

    @Test
    @DisplayName("The same seed plays the same games")
    void testSameSeedPlaysSameGames() {
        BenchmarkConfig config = config(7L, "hard", "moderate", "easy");
        for (int game = 0; game < GAMES; game++) {
            assertEquals(comparable(SimulatedGame.play(config, game)), comparable(SimulatedGame.play(config, game)), "Game " + game + " differs");
        }
    }

    @Test
    @DisplayName("Different seeds play different games")
    void testDifferentSeedsPlayDifferentGames() {
        List<GameResult> first = playAll(config(1L, "hard", "moderate"));
        List<GameResult> second = playAll(config(2L, "hard", "moderate"));
        assertNotEquals(first.stream().map(SeededGameTest::comparable).toList(), second.stream().map(SeededGameTest::comparable).toList());
    }

    @Test
    @DisplayName("Parallel runs with the same seed give the same results")
    void testParallelRunsAreReproducible() throws InterruptedException {
        BenchmarkConfig config = new BenchmarkConfig(config(5L, "hard", "moderate").table(), GAMES * 2, GRID, GRID, 1, 3, 5L,
                Path.of("target/benchmark-test")).validated();
        List<List<Object>> first = BenchmarkRunner.run(config, _ -> {
        }).stream().sorted(Comparator.comparingInt(GameResult::gameIndex)).map(SeededGameTest::comparable).toList();
        List<List<Object>> second = BenchmarkRunner.run(config, _ -> {
        }).stream().sorted(Comparator.comparingInt(GameResult::gameIndex)).map(SeededGameTest::comparable).toList();
        assertEquals(first, second);
    }

    private static List<GameResult> playAll(BenchmarkConfig config) {
        return IntStream.range(0, GAMES).mapToObj(it -> SimulatedGame.play(config, it)).toList();
    }

    private static BenchmarkConfig config(long seed, String... table) {
        List<Contestant> contestants = Arrays.stream(table).map(Contestants::get).toList();
        return new BenchmarkConfig(contestants, GAMES, GRID, GRID, 1, 1, seed, Path.of("target/benchmark-test")).validated();
    }

    /** Everything except the measured thinking time, which depends on the machine. */
    private static List<Object> comparable(GameResult game) {
        assertTrue(game.isSuccessful(), "Game " + game.gameIndex() + " failed: " + game.error());
        return List.of(game.tilesPlaced(), game.seats().stream()
                .map(it -> List.of(it.contestant(), it.score(), it.castle(), it.road(), it.monastery(), it.fields(), it.moves())).toList());
    }
}
