package carcassonne.benchmark;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.IntConsumer;

/**
 * Plays the games of a benchmark, optionally several in parallel. Every game owns its settings, state machine and AIs,
 * so games do not influence each other.
 */
public final class BenchmarkRunner {
    private static final long STACK_SIZE = 64L * 1024 * 1024; // AI turns recurse through the state machine
    private static final String THREAD_NAME = "benchmark-";

    private BenchmarkRunner() {
    }

    /**
     * Plays all games of the benchmark.
     * @param config is the benchmark configuration.
     * @param onGameFinished is called with the number of finished games after each game, from the calling thread.
     * @return the results ordered by game index.
     * @throws InterruptedException if the calling thread is interrupted while waiting.
     */
    public static List<GameResult> run(BenchmarkConfig config, IntConsumer onGameFinished) throws InterruptedException {
        int[] counter = new int[1];
        ExecutorService executor = Executors.newFixedThreadPool(config.threads(), runnable -> {
            Thread thread = new Thread(null, runnable, THREAD_NAME + counter[0]++, STACK_SIZE);
            thread.setDaemon(true);
            return thread;
        });
        try {
            List<Future<GameResult>> futures = new ArrayList<>();
            for (int game = 0; game < config.games(); game++) {
                int gameIndex = game;
                futures.add(executor.submit(() -> SimulatedGame.play(config, gameIndex)));
            }
            List<GameResult> results = new ArrayList<>();
            for (Future<GameResult> future : futures) {
                results.add(await(future));
                onGameFinished.accept(results.size());
            }
            return results;
        } finally {
            executor.shutdownNow();
        }
    }

    private static GameResult await(Future<GameResult> future) throws InterruptedException {
        try {
            return future.get();
        } catch (ExecutionException exception) {
            throw new IllegalStateException("Benchmark game crashed outside the game loop", exception.getCause());
        }
    }
}
