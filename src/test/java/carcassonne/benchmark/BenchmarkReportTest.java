package carcassonne.benchmark;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import carcassonne.benchmark.BenchmarkReport.ContestantSummary;
import carcassonne.benchmark.BenchmarkReport.Estimate;
import carcassonne.benchmark.BenchmarkReport.WinRate;
import carcassonne.benchmark.GameResult.SeatResult;

/**
 * Tests the statistics and the seating of the AI benchmark with hand-calculated data.
 */
class BenchmarkReportTest {
    private static final double DELTA = 0.001;

    @Test
    @DisplayName("Estimate is the mean with a 95% normal interval")
    void testEstimate() {
        Estimate estimate = Estimate.of(List.of(1.0, 2.0, 3.0));
        assertEquals(2.0, estimate.mean(), DELTA);
        assertEquals(1.96 * Math.sqrt(1.0 / 3), estimate.halfWidth(), DELTA);
        assertEquals(0.0, Estimate.of(List.of(5.0)).halfWidth(), DELTA);
        assertTrue(Double.isNaN(Estimate.of(List.of()).mean()));
    }

    @Test
    @DisplayName("Win rate uses the Wilson score interval")
    void testWinRate() {
        WinRate winRate = WinRate.of(5, 10);
        assertEquals(0.5, winRate.rate(), DELTA);
        assertEquals(0.2366, winRate.low(), DELTA);
        assertEquals(0.7634, winRate.high(), DELTA);
        assertEquals(1.0, WinRate.of(10, 10).high(), DELTA);
    }

    @Test
    @DisplayName("Summary counts ties fractionally and computes the margin to the other seats")
    void testSummary() {
        GameResult won = game(0, seat(0, "a", 30, 1.0), seat(1, "b", 10, 0.0));
        GameResult tied = game(1, seat(0, "b", 20, 0.5), seat(1, "a", 20, 0.5));
        GameResult failed = GameResult.failed(2, "boom");
        List<ContestantSummary> summaries = BenchmarkReport.summarize(List.of(won, tied, failed));

        ContestantSummary a = summaries.get(0);
        assertEquals("a", a.name());
        assertEquals(2, a.seatsPlayed());
        assertEquals(25.0, a.score().mean(), DELTA);
        assertEquals(10.0, a.margin().mean(), DELTA); // (+20 and 0)
        assertEquals(0.75, a.winRate().rate(), DELTA);
        ContestantSummary b = summaries.get(1);
        assertEquals(15.0, b.score().mean(), DELTA);
        assertEquals(-10.0, b.margin().mean(), DELTA);
        assertEquals(0.25, b.winRate().rate(), DELTA);
    }

    @Test
    @DisplayName("Report lists failures and the head to head result")
    void testMarkdownAndCsv() {
        BenchmarkConfig config = config(List.of("hard", "moderate"), 3);
        List<GameResult> results = List.of(game(0, seat(0, "hard", 30, 1.0), seat(1, "moderate", 10, 0.0)),
                game(1, seat(0, "moderate", 12, 0.0), seat(1, "hard", 14, 1.0)), GameResult.failed(2, "boom"));
        String report = BenchmarkReport.markdown(config, results, Duration.ofSeconds(2));
        assertTrue(report.contains("2 finished, 1 failed"), report);
        assertTrue(report.contains("hard - moderate: 11.0"), report); // (+20 and +2)
        assertTrue(report.contains("game 2: boom"), report);
        assertEquals(1 + 4, BenchmarkReport.csv(results).lines().count());
    }

    @Test
    @DisplayName("Seating rotates so every contestant sits everywhere")
    void testSeatingRotation() {
        BenchmarkConfig config = config(List.of("easy", "moderate", "hard"), 3);
        assertEquals(List.of("easy", "moderate", "hard"), config.seating(0).stream().map(Contestant::name).toList());
        assertEquals(List.of("moderate", "hard", "easy"), config.seating(1).stream().map(Contestant::name).toList());
        assertEquals(List.of("easy", "moderate", "hard"), config.seating(3).stream().map(Contestant::name).toList());
    }

    @Test
    @DisplayName("Unknown contestants are rejected with the list of valid names")
    void testUnknownContestant() {
        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class, () -> Contestants.get("nope"));
        assertTrue(exception.getMessage().contains("hard"), exception.getMessage());
    }

    private static BenchmarkConfig config(List<String> table, int games) {
        return new BenchmarkConfig(table.stream().map(Contestants::get).toList(), games, 9, 9, 1, 1, 1L, Path.of("target/benchmark-test"));
    }

    private static GameResult game(int index, SeatResult... seats) {
        return new GameResult(index, List.of(seats), 10, null);
    }

    private static SeatResult seat(int seat, String contestant, int score, double winShare) {
        return new SeatResult(0, seat, contestant, score, 0, 0, 0, 0, winShare, 1_000_000, 2);
    }
}
