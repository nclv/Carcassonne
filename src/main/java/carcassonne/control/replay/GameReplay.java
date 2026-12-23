package carcassonne.control.replay;

import carcassonne.control.GameUserInterface;
import carcassonne.control.state.StateGameOver;
import carcassonne.control.state.StateMachine;
import carcassonne.model.terrain.TerrainType;
import carcassonne.settings.GameSettings;

/**
 * Plays a recorded game again with a {@link ReplayAI}, on the game logic thread of the caller and without delays.
 */
public final class GameReplay {

    private GameReplay() {
        // static utility
    }

    /**
     * Creates the settings of a recorded game. All players are computer-controlled and there is no AI delay.
     * @param record is the record.
     * @return the settings.
     */
    public static GameSettings settingsOf(GameRecord record) {
        GameSettings settings = new GameSettings();
        settings.setAIMoveDelay(0);
        settings.setNumberOfPlayers(record.playerCount());
        settings.setGridWidth(record.gridWidth());
        settings.setGridHeight(record.gridHeight());
        settings.setTilesPerPlayer(record.tilesPerPlayer());
        settings.setStackSizeMultiplier(record.stackSizeMultiplier());
        settings.setTileStackSeed(record.tileStackSeed());
        settings.setAllowEnclaves(record.allowEnclaves());
        settings.setAllowFortifying(record.allowFortifying());
        settings.setSplitPatternScore(record.splitPatternScore());
        for (TerrainType type : TerrainType.basicTerrain()) {
            if (settings.getMeepleRule(type) != record.meepleRules().get(type)) {
                settings.toggleMeepleRule(type);
            }
        }
        record.tileQuantities().forEach((type, quantity) -> settings.getTileDistribution().setQuantity(type, quantity));
        for (int player = 0; player < record.playerCount(); player++) {
            settings.setPlayerComputerControlled(true, player);
        }
        return settings;
    }

    /**
     * Plays the record from the start. The replay records itself, so the result can be compared with the original: a
     * faithful replay of a finished game has the same decisions and the same final scores.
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
