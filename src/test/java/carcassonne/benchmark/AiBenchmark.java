package carcassonne.benchmark;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Entry point of the AI benchmark. The name deliberately does not end in {@code Test}, so the normal build skips it.
 * Run it explicitly, for example
 * {@code mvn test -Dtest=AiBenchmark -Dbenchmark.table=hard,moderate -Dbenchmark.games=100}. See
 * {@link BenchmarkConfig#fromSystemProperties()} for all properties.
 */
class AiBenchmark {

    @Test
    @DisplayName("Plays the configured AI benchmark and writes the report")
    void run() throws IOException, InterruptedException {
        BenchmarkConfig config = BenchmarkConfig.fromSystemProperties().validated();
        PrintStream console = System.out;
        long start = System.nanoTime();
        List<GameResult> results;
        System.setOut(new PrintStream(OutputStream.nullOutputStream())); // a finished game prints its patterns
        try {
            results = BenchmarkRunner.run(config, finished -> {
                if (finished % Math.max(1, config.games() / 10) == 0 || finished == config.games()) {
                    console.println("Finished " + finished + " of " + config.games() + " games");
                }
            });
        } finally {
            System.setOut(console);
        }
        Duration elapsed = Duration.ofNanos(System.nanoTime() - start);
        String report = BenchmarkReport.markdown(config, results, elapsed);
        Files.createDirectories(config.outputDirectory());
        Path reportFile = config.outputDirectory().resolve("report.md");
        Files.writeString(reportFile, report, StandardCharsets.UTF_8);
        Files.writeString(config.outputDirectory().resolve("results.csv"), BenchmarkReport.csv(results), StandardCharsets.UTF_8);
        console.println(report);
        console.println("Report written to " + reportFile.toAbsolutePath());
        long failedGames = results.stream().filter(it -> !it.isSuccessful()).count();
        assertEquals(0, failedGames, "Some games failed, see the report");
    }
}
