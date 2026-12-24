package carcassonne.benchmark;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Plays complete computer games with the official tile set.
 */
class OfficialGameTest {
    private static final int GAMES = 4;
    private static final int OFFICIAL_TILES = 72;

    @Test
    @DisplayName("Computer players finish games with the official 72 tiles")
    void testGamesWithOfficialTiles() {
        List<Contestant> table = List.of(Contestants.get("hard"), Contestants.get("moderate"));
        BenchmarkConfig config = new BenchmarkConfig(table, GAMES, 45, 27, 1, 1, 3L, Path.of("target/benchmark-test")).validated();
        for (int game = 0; game < GAMES; game++) {
            GameResult result = SimulatedGame.play(config, game, "official");
            assertTrue(result.isSuccessful(), "Game " + game + " failed: " + result.error());
            assertTrue(result.tilesPlaced() > OFFICIAL_TILES / 2 && result.tilesPlaced() <= OFFICIAL_TILES, // unplaceable tiles stay unplayed
                    "Game " + game + " placed " + result.tilesPlaced() + " tiles");
        }
    }
}
