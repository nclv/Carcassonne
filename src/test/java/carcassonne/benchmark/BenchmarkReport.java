package carcassonne.benchmark;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.ToIntFunction;
import java.util.stream.Collectors;

import carcassonne.benchmark.GameResult.SeatResult;

/**
 * Turns the raw results of a benchmark into statistics and renders them as Markdown and CSV.
 */
public final class BenchmarkReport {
    private static final double Z_95 = 1.96;
    private static final double NANOS_PER_MILLI = 1_000_000.0;

    private BenchmarkReport() {
    }

    /**
     * Mean of a sample with the half width of its 95% confidence interval (normal approximation).
     * @param mean is the sample mean.
     * @param halfWidth is the half width of the interval, zero for fewer than two values.
     */
    public record Estimate(double mean, double halfWidth) {

        /**
         * Estimates the mean of a sample.
         * @param values are the sample values.
         * @return the estimate, which is NaN for an empty sample.
         */
        public static Estimate of(List<Double> values) {
            int n = values.size();
            if (n == 0) {
                return new Estimate(Double.NaN, Double.NaN);
            }
            double mean = values.stream().mapToDouble(Double::doubleValue).average().orElseThrow();
            if (n < 2) {
                return new Estimate(mean, 0);
            }
            double variance = values.stream().mapToDouble(it -> (it - mean) * (it - mean)).sum() / (n - 1);
            return new Estimate(mean, Z_95 * Math.sqrt(variance / n));
        }
    }

    /**
     * Wilson score interval of a win rate.
     * @param rate is the observed share of wins, where ties count fractionally.
     * @param low is the lower bound of the 95% interval.
     * @param high is the upper bound of the 95% interval.
     */
    public record WinRate(double rate, double low, double high) {

        /**
         * Computes the win rate and its interval.
         * @param wins is the number of wins, ties counting fractionally.
         * @param games is the number of games.
         * @return the win rate.
         */
        public static WinRate of(double wins, int games) {
            if (games == 0) {
                return new WinRate(Double.NaN, Double.NaN, Double.NaN);
            }
            double p = wins / games;
            double z2 = Z_95 * Z_95;
            double denominator = 1 + z2 / games;
            double center = (p + z2 / (2 * games)) / denominator;
            double margin = Z_95 * Math.sqrt(p * (1 - p) / games + z2 / (4.0 * games * games)) / denominator;
            return new WinRate(p, Math.max(0, center - margin), Math.min(1, center + margin));
        }
    }

    /**
     * Statistics of one contestant over all seats it played.
     * @param name is the name of the contestant.
     * @param seatsPlayed is the number of seats it played.
     * @param score is the average final score.
     * @param margin is the average score minus the average score of the other seats of the same game.
     * @param winRate is the share of won games.
     * @param castle is the average score from castles.
     * @param road is the average score from roads.
     * @param monastery is the average score from monasteries.
     * @param fields is the average score from fields.
     * @param thinkMillisPerMove is the average calculation time per move.
     */
    public record ContestantSummary(String name, int seatsPlayed, Estimate score, Estimate margin, WinRate winRate, double castle, double road,
            double monastery, double fields, double thinkMillisPerMove) {
    }

    /**
     * Summarizes the successful games per contestant.
     * @param results are the game results.
     * @return one summary per contestant in order of first appearance.
     */
    public static List<ContestantSummary> summarize(List<GameResult> results) {
        Map<String, List<SeatResult>> seatsByContestant = new LinkedHashMap<>();
        Map<String, List<Double>> margins = new LinkedHashMap<>();
        for (GameResult game : successful(results)) {
            double total = game.seats().stream().mapToInt(SeatResult::score).sum();
            for (SeatResult seat : game.seats()) {
                seatsByContestant.computeIfAbsent(seat.contestant(), _ -> new ArrayList<>()).add(seat);
                double othersAverage = (total - seat.score()) / (game.seats().size() - 1);
                margins.computeIfAbsent(seat.contestant(), _ -> new ArrayList<>()).add(seat.score() - othersAverage);
            }
        }
        List<ContestantSummary> summaries = new ArrayList<>();
        for (Map.Entry<String, List<SeatResult>> entry : seatsByContestant.entrySet()) {
            List<SeatResult> seats = entry.getValue();
            double wins = seats.stream().mapToDouble(SeatResult::winShare).sum();
            long thinkNanos = seats.stream().mapToLong(SeatResult::thinkNanos).sum();
            int moves = seats.stream().mapToInt(SeatResult::moves).sum();
            summaries.add(new ContestantSummary(entry.getKey(), seats.size(), Estimate.of(seats.stream().map(it -> (double) it.score()).toList()),
                    Estimate.of(margins.get(entry.getKey())), WinRate.of(wins, seats.size()), average(seats, SeatResult::castle),
                    average(seats, SeatResult::road), average(seats, SeatResult::monastery), average(seats, SeatResult::fields),
                    moves == 0 ? 0 : thinkNanos / NANOS_PER_MILLI / moves));
        }
        return summaries;
    }

    /**
     * Renders the Markdown report.
     * @param config is the configuration of the run.
     * @param results are the game results.
     * @param elapsed is the wall-clock time of the whole run.
     * @return the report.
     */
    public static String markdown(BenchmarkConfig config, List<GameResult> results, Duration elapsed) {
        List<GameResult> successful = successful(results);
        StringBuilder report = new StringBuilder("# AI benchmark\n\n");
        report.append("- Table: ").append(config.table().stream().map(Contestant::name).collect(Collectors.joining(", ")))
                .append(" (seating rotates every game)\n");
        report.append(text("- Games: %d finished, %d failed, grid %dx%d, %d tile(s) in hand, %d thread(s), seed %d, %.1f s\n", successful.size(),
                results.size() - successful.size(), config.gridWidth(), config.gridHeight(), config.tilesPerPlayer(), config.threads(), config.seed(),
                elapsed.toMillis() / 1000.0));
        report.append("- Games are seeded: the same seed, table and number of games reproduce these results, except for the timings.\n\n");
        appendContestants(report, summarize(results));
        appendSeats(report, successful);
        appendHeadToHead(report, successful);
        appendFailures(report, results);
        return report.toString();
    }

    /**
     * Renders the raw results with one line per game and seat.
     * @param results are the game results.
     * @return the CSV text including the header.
     */
    public static String csv(List<GameResult> results) {
        StringBuilder csv = new StringBuilder("game,seat,contestant,score,castle,road,monastery,fields,win_share,think_ms,moves\n");
        for (GameResult game : successful(results)) {
            for (SeatResult seat : game.seats()) {
                csv.append(
                        text("%d,%d,%s,%d,%d,%d,%d,%d,%.4f,%.3f,%d\n", seat.gameIndex(), seat.seat(), seat.contestant(), seat.score(), seat.castle(),
                                seat.road(), seat.monastery(), seat.fields(), seat.winShare(), seat.thinkNanos() / NANOS_PER_MILLI, seat.moves()));
            }
        }
        return csv.toString();
    }

    private static void appendContestants(StringBuilder report, List<ContestantSummary> summaries) {
        report.append("## Contestants\n\n");
        report.append("| AI | Seats | Avg score | Avg margin | Win rate | Castle | Road | Monastery | Fields | ms/move |\n");
        report.append("|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|\n");
        for (ContestantSummary summary : summaries) {
            report.append(text("| %s | %d | %s | %s | %.1f%% [%.1f, %.1f] | %.1f | %.1f | %.1f | %.1f | %.1f |\n", summary.name(),
                    summary.seatsPlayed(), format(summary.score()), format(summary.margin()), 100 * summary.winRate().rate(),
                    100 * summary.winRate().low(), 100 * summary.winRate().high(), summary.castle(), summary.road(), summary.monastery(),
                    summary.fields(), summary.thinkMillisPerMove()));
        }
        report.append("\nMargin is the own score minus the average score of the other seats. Intervals are 95%.\n\n");
    }

    private static void appendSeats(StringBuilder report, List<GameResult> successful) {
        Map<Integer, List<SeatResult>> bySeat = new LinkedHashMap<>();
        for (GameResult game : successful) {
            for (SeatResult seat : game.seats()) {
                bySeat.computeIfAbsent(seat.seat(), _ -> new ArrayList<>()).add(seat);
            }
        }
        report.append("## Seats\n\n| Seat | Avg score | Win rate |\n|---:|---:|---:|\n");
        bySeat.entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(entry -> {
            List<SeatResult> seats = entry.getValue();
            WinRate winRate = WinRate.of(seats.stream().mapToDouble(SeatResult::winShare).sum(), seats.size());
            report.append(text("| %d | %s | %.1f%% |\n", entry.getKey(), format(Estimate.of(seats.stream().map(it -> (double) it.score()).toList())),
                    100 * winRate.rate()));
        });
        report.append("\nA large gap between seats means the turn order matters; the rotating seating cancels it between contestants.\n\n");
    }

    private static void appendHeadToHead(StringBuilder report, List<GameResult> successful) {
        List<String> names = successful.stream().flatMap(it -> it.seats().stream()).map(SeatResult::contestant).distinct().sorted().toList();
        if (names.size() != 2) {
            return;
        }
        String first = names.get(0);
        String second = names.get(1);
        List<Double> differences = new ArrayList<>();
        int firstWins = 0;
        int secondWins = 0;
        int ties = 0;
        for (GameResult game : successful) {
            double firstScore = averageScore(game, first);
            double secondScore = averageScore(game, second);
            differences.add(firstScore - secondScore);
            if (firstScore > secondScore) {
                firstWins++;
            } else if (secondScore > firstScore) {
                secondWins++;
            } else {
                ties++;
            }
        }
        report.append("## Head to head\n\n");
        report.append(text("%s - %s: %s points per game. %s won %d, %s won %d, %d tied.\n\n", first, second, format(Estimate.of(differences)), first,
                firstWins, second, secondWins, ties));
    }

    private static void appendFailures(StringBuilder report, List<GameResult> results) {
        List<GameResult> failed = results.stream().filter(it -> !it.isSuccessful()).sorted(Comparator.comparingInt(GameResult::gameIndex)).toList();
        if (failed.isEmpty()) {
            return;
        }
        report.append("## Failed games\n\n");
        failed.forEach(it -> report.append(text("- game %d: %s\n", it.gameIndex(), it.error())));
        report.append('\n');
    }

    private static double averageScore(GameResult game, String contestant) {
        return game.seats().stream().filter(it -> it.contestant().equals(contestant)).mapToInt(SeatResult::score).average().orElse(Double.NaN);
    }

    private static double average(List<SeatResult> seats, ToIntFunction<SeatResult> extractor) {
        return seats.stream().mapToInt(extractor).average().orElse(Double.NaN);
    }

    private static List<GameResult> successful(List<GameResult> results) {
        return results.stream().filter(GameResult::isSuccessful).toList();
    }

    private static String format(Estimate estimate) {
        return text("%.1f ±%.1f", estimate.mean(), estimate.halfWidth());
    }

    private static String text(String pattern, Object... arguments) {
        return String.format(Locale.ROOT, pattern, arguments);
    }
}
