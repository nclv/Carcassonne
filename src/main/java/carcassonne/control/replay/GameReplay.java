package carcassonne.control.replay;

import java.util.Optional;

import carcassonne.control.GameUserInterface;
import carcassonne.control.state.StateGameOver;
import carcassonne.control.state.StateMachine;
import carcassonne.model.terrain.TerrainType;
import carcassonne.settings.GameSettings;

/**
 * Plays a recorded game again with a {@link ReplayAI}, on the game logic thread of the caller.
 */
public final class GameReplay {

    private GameReplay() {
        // static utility
    }

    /**
     * Sets the rules of a recorded game on settings: player count, grid, hand, stack, rules, meeple rules, tile
     * distribution and the seed of the tile stack. Whether players are computer-controlled and the AI move delay are not
     * changed.
     * @param record is the record.
     * @param settings are the settings to change.
     */
    public static void apply(GameRecord record, GameSettings settings) {
        settings.setNumberOfPlayers(record.playerCount());
        settings.setGridWidth(record.gridWidth());
        settings.setGridHeight(record.gridHeight());
        settings.setTilesPerPlayer(record.tilesPerPlayer());
        settings.setStackSizeMultiplier(record.stackSizeMultiplier());
        settings.setTileStackSeed(record.tileStackSeed());
        settings.setAllowEnclaves(record.allowEnclaves());
        settings.setAllowFortifying(record.allowFortifying());
        settings.setSplitPatternScore(record.splitPatternScore());
        settings.setKingAndRobber(record.kingAndRobber());
        for (TerrainType type : TerrainType.basicTerrain()) {
            if (settings.getMeepleRule(type) != record.meepleRules().get(type)) {
                settings.toggleMeepleRule(type);
            }
        }
        settings.getTileDistribution().reset();
        record.tileQuantities().forEach((type, quantity) -> settings.getTileDistribution().setQuantity(type, quantity));
    }

    /**
     * Sets the rules of a recorded game on settings and makes all its players computer-controlled, until the returned
     * action is run. The AI move delay stays as it is, so a replay in a window can be watched.
     * @param record is the record.
     * @param settings are the settings to change.
     * @return the action that restores the previous rules, seed and control of the players.
     */
    public static Runnable applyTemporarily(GameRecord record, GameSettings settings) {
        GameRecord previous = GameRecord.start(settings, settings.getNumberOfPlayers(), 0L);
        Optional<Long> previousSeed = settings.getTileStackSeed();
        boolean[] previousControl = new boolean[GameSettings.MAXIMAL_PLAYERS];
        for (int player = 0; player < previousControl.length; player++) {
            previousControl[player] = settings.isPlayerComputerControlled(player);
        }
        apply(record, settings);
        for (int player = 0; player < record.playerCount(); player++) {
            settings.setPlayerComputerControlled(true, player);
        }
        return () -> {
            apply(previous, settings);
            settings.setTileStackSeed(previousSeed.orElse(null));
            for (int player = 0; player < previousControl.length; player++) {
                settings.setPlayerComputerControlled(previousControl[player], player);
            }
        };
    }

    /**
     * Creates the settings of a recorded game for a headless replay. All its players are computer-controlled and there is
     * no AI move delay.
     * @param record is the record.
     * @return the settings.
     */
    public static GameSettings settingsOf(GameRecord record) {
        GameSettings settings = new GameSettings();
        settings.setAIMoveDelay(0);
        apply(record, settings);
        for (int player = 0; player < record.playerCount(); player++) {
            settings.setPlayerComputerControlled(true, player);
        }
        return settings;
    }

    /**
     * Plays the record from the start. The replay records itself, so the result can be compared with the original: a
     * faithful replay of a game that ended has the same decisions and the same final scores.
     * @param record is the record to play.
     * @param userInterface presents the replayed game, e.g. a test double that ignores everything.
     * @return the record of the replay. It has no scores if the record ended before the game was over and it was not
     * aborted.
     * @throws IllegalStateException if a recorded decision is not legal in the replayed game.
     */
    public static GameRecord play(GameRecord record, GameUserInterface userInterface) {
        GameSettings settings = settingsOf(record);
        StateMachine machine = new StateMachine(userInterface, new ReplayAI(settings, record), settings);
        try {
            machine.getCurrentState().newRound(record.playerCount());
        } catch (ReplayAI.ReplayFinishedException _) {
            // the record ends here, either unfinished or aborted
        }
        if ( record.aborted() && !(machine.getCurrentState() instanceof StateGameOver)) {
            machine.getCurrentState().abortGame();
        }
        return machine.getRecorder().getRecord().orElseThrow();
    }
}
