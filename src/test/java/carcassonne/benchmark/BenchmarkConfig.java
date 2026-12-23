package carcassonne.benchmark;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Configuration of a benchmark run.
 * @param table are the contestants at the table, one per seat. The seating rotates from game to game.
 * @param games is the number of games to play.
 * @param gridWidth is the width of the grid in tiles.
 * @param gridHeight is the height of the grid in tiles.
 * @param tilesPerPlayer is the number of tiles in each player's hand.
 * @param threads is the number of games that are simulated in parallel.
 * @param seed seeds all randomness of the benchmark: the tile stack of game n depends only on the seed and n, and every
 * seat's AI gets a random source seeded from the seed, the game index and the seat.
 * @param outputDirectory is where the report and the raw results are written.
 */
public record BenchmarkConfig(List<Contestant> table, int games, int gridWidth, int gridHeight, int tilesPerPlayer, int threads, long seed,
        Path outputDirectory) {

    private static final String PREFIX = "benchmark.";

    /**
     * Reads the configuration from system properties, for example {@code -Dbenchmark.table=hard,moderate}.
     * @return the configuration, using defaults for missing properties.
     */
    public static BenchmarkConfig fromSystemProperties() {
        List<Contestant> table = new ArrayList<>();
        for (String name : System.getProperty(PREFIX + "table", "hard,moderate").split(",")) {
            table.add(Contestants.get(name));
        }
        int games = Integer.getInteger(PREFIX + "games", 100);
        String[] grid = System.getProperty(PREFIX + "grid", "45x27").split("x");
        int threads = Integer.getInteger(PREFIX + "threads", Math.max(1, Runtime.getRuntime().availableProcessors() / 2));
        long seed = Long.getLong(PREFIX + "seed", 1L);
        Path output = Path.of(System.getProperty(PREFIX + "out", "target/benchmark"));
        return new BenchmarkConfig(table, games, Integer.parseInt(grid[0]), Integer.parseInt(grid[1]), Integer.getInteger(PREFIX + "hand", 1),
                threads, seed, output);
    }

    /**
     * Validates the configuration.
     * @return this configuration.
     * @throws IllegalArgumentException if a value is out of range.
     */
    public BenchmarkConfig validated() {
        if (table.size() < 2 || table.size() > 5) {
            throw new IllegalArgumentException("A table needs 2 to 5 contestants, got " + table.size());
        }
        if (games < 1 || threads < 1) {
            throw new IllegalArgumentException("Games and threads must be positive.");
        }
        return this;
    }

    /**
     * Returns the table for a game with the seating rotated by the game index, so every contestant sits in every seat
     * equally often when the number of games is a multiple of the table size.
     * @param gameIndex is the index of the game.
     * @return the contestants in seating order.
     */
    public List<Contestant> seating(int gameIndex) {
        List<Contestant> seating = new ArrayList<>(table.size());
        for (int seat = 0; seat < table.size(); seat++) {
            seating.add(table.get((seat + gameIndex) % table.size()));
        }
        return seating;
    }
}
