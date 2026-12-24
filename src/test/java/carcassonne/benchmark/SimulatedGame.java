package carcassonne.benchmark;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Random;

import carcassonne.control.state.StateExposingStateMachine;
import carcassonne.control.state.StateGameOver;
import carcassonne.model.Player;
import carcassonne.model.Round;
import carcassonne.model.ai.ArtificialIntelligence;
import carcassonne.model.grid.Grid;
import carcassonne.model.terrain.TerrainType;
import carcassonne.model.tile.TileDistributionPreset;
import carcassonne.settings.GameSettings;
import carcassonne.testutils.TestUserInterface;

/**
 * Plays one complete game of computer players synchronously, without a UI, threads or delays.
 */
final class SimulatedGame {

    private SimulatedGame() {
    }

    /**
     * Plays one game of the benchmark.
     * @param config is the benchmark configuration.
     * @param gameIndex is the index of the game, which determines the seating.
     * @return the result, which describes the failure if the game could not be finished.
     */
    static GameResult play(BenchmarkConfig config, int gameIndex) {
        return play(config, gameIndex, System.getProperty("benchmark.preset"));
    }

    /**
     * Plays one game of the benchmark with a tile distribution preset.
     * @param config is the benchmark configuration.
     * @param gameIndex is the index of the game, which determines the seating.
     * @param preset is the name of a {@link TileDistributionPreset}, or null for the default distribution.
     * @return the result, which describes the failure if the game could not be finished.
     */
    static GameResult play(BenchmarkConfig config, int gameIndex, String preset) {
        List<Contestant> seating = config.seating(gameIndex);
        GameSettings settings = new GameSettings();
        if (preset != null) {
            TileDistributionPreset.valueOf(preset.toUpperCase(Locale.ROOT)).applyTo(settings.getTileDistribution());
        }
        settings.setAIMoveDelay(0);
        settings.setGridWidth(config.gridWidth());
        settings.setGridHeight(config.gridHeight());
        settings.setTilesPerPlayer(config.tilesPerPlayer());
        settings.setTileStackSeed((long) Objects.hash(config.seed(), gameIndex));
        List<ArtificialIntelligence> intelligences = new ArrayList<>();
        for (int seat = 0; seat < seating.size(); seat++) {
            settings.setPlayerComputerControlled(true, seat);
            Random random = new Random(Objects.hash(config.seed(), gameIndex, seat));
            intelligences.add(seating.get(seat).create(settings, seat, random));
        }
        SeatDispatchingAI dispatcher = new SeatDispatchingAI(intelligences);
        StateExposingStateMachine machine = new StateExposingStateMachine(TestUserInterface.create(false), dispatcher, settings, false);
        try {
            machine.getCurrentState().newRound(seating.size());
        } catch (RuntimeException | StackOverflowError exception) {
            return GameResult.failed(gameIndex, exception.toString());
        }
        if (!(machine.getCurrentState() instanceof StateGameOver)) {
            return GameResult.failed(gameIndex, "Game ended in " + machine.getCurrentState().getClass().getSimpleName());
        }
        return collect(gameIndex, seating, machine, dispatcher);
    }

    private static GameResult collect(int gameIndex, List<Contestant> seating, StateExposingStateMachine machine, SeatDispatchingAI dispatcher) {
        Round round = machine.getRound();
        int best = 0;
        for (int seat = 0; seat < seating.size(); seat++) {
            best = Math.max(best, round.getPlayer(seat).getScore());
        }
        int winners = 0;
        for (int seat = 0; seat < seating.size(); seat++) {
            if (round.getPlayer(seat).getScore() == best) {
                winners++;
            }
        }
        List<GameResult.SeatResult> results = new ArrayList<>();
        for (int seat = 0; seat < seating.size(); seat++) {
            Player player = round.getPlayer(seat);
            double winShare = player.getScore() == best ? 1.0 / winners : 0.0;
            results.add(new GameResult.SeatResult(gameIndex, seat, seating.get(seat).name(), player.getScore(),
                    player.getTerrainScore(TerrainType.CASTLE), player.getTerrainScore(TerrainType.ROAD),
                    player.getTerrainScore(TerrainType.MONASTERY), player.getTerrainScore(TerrainType.FIELDS), winShare, dispatcher.thinkNanos(seat),
                    dispatcher.moves(seat)));
        }
        return new GameResult(gameIndex, results, countPlacedTiles(machine.getGrid()), null);
    }

    private static int countPlacedTiles(Grid grid) {
        int placed = 0;
        for (int x = 0; x < grid.getWidth(); x++) {
            for (int y = 0; y < grid.getHeight(); y++) {
                if (grid.getSpot(x, y).isOccupied()) {
                    placed++;
                }
            }
        }
        return placed - 1; // the foundation tile is not drawn from the stack
    }
}
