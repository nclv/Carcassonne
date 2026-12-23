package carcassonne.benchmark;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Smoke test that plays a few real games with every registered AI, so the benchmark cannot silently rot.
 */
class AiBenchmarkSmokeTest {

    @Test
    @DisplayName("All registered AIs finish games against each other")
    void testAllContestantsFinishGames() throws InterruptedException {
        List<Contestant> table = Contestants.names().stream().map(Contestants::get).toList();
        BenchmarkConfig config = new BenchmarkConfig(table, table.size(), 9, 9, 1, 2, 1L, Path.of("target/benchmark-test"));

        List<GameResult> results = BenchmarkRunner.run(config.validated(), _ -> {
        });

        assertEquals(config.games(), results.size());
        for (GameResult game : results) {
            assertTrue(game.isSuccessful(), "Game " + game.gameIndex() + " failed: " + game.error());
            assertEquals(table.size(), game.seats().size());
            assertTrue(game.tilesPlaced() > 0, "No tile was placed in game " + game.gameIndex());
            assertTrue(game.seats().stream().anyMatch(it -> it.winShare() > 0), "A game needs a winner");
        }
        List<BenchmarkReport.ContestantSummary> summaries = BenchmarkReport.summarize(results);
        assertEquals(table.size(), summaries.size());
        summaries.forEach(it -> assertEquals(config.games(), it.seatsPlayed(), it.name() + " should sit once per rotation"));
    }
}
