package carcassonne.control.replay;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import carcassonne.control.replay.GameRecord.Decision;
import carcassonne.control.replay.GameRecord.Move;
import carcassonne.control.state.StateExposingStateMachine;
import carcassonne.model.ai.RuleBasedAI;
import carcassonne.settings.GameSettings;
import carcassonne.testutils.TestUserInterface;

/**
 * Tests that recorded games can be written, read and played again.
 */
class GameReplayTest {
    private static final int SMALL_GRID = 9;

    @Test
    @DisplayName("A replay has the same decisions and scores as the recorded game")
    void testReplayReproducesGame() {
        for (int hand : new int[] {1, 3}) {
            GameRecord record = playRecordedGame(3, hand, 11L);
            assertFalse(record.decisions().isEmpty());
            assertEquals(3, record.scores().size());
            assertFalse(record.aborted());
            assertEquals(record.toText(), GameReplay.play(record, TestUserInterface.create(false)).toText(), "Hand of " + hand);
        }
    }

    @Test
    @DisplayName("The text format keeps the whole record")
    void testTextRoundTrip() {
        GameRecord record = playRecordedGame(2, 1, 5L);
        assertEquals(record, GameRecord.parse(record.toText()));
        assertEquals(record, GameRecord.parse("# a comment\n\n" + record.toText() + "\n# another comment\n"));
    }

    @Test
    @DisplayName("A record that ends early is played up to its end")
    void testUnfinishedRecord() {
        GameRecord record = playRecordedGame(2, 1, 8L);
        GameRecord unfinished = record.withDecisions(record.decisions().subList(0, 6)).withResult(List.of(), false);
        GameRecord replayed = GameReplay.play(unfinished, TestUserInterface.create(false));
        assertEquals(unfinished.decisions(), replayed.decisions());
        assertTrue(replayed.scores().isEmpty());
    }

    @Test
    @DisplayName("A move that is not legal is rejected")
    void testIllegalMove() {
        GameRecord record = playRecordedGame(2, 1, 3L);
        List<Decision> decisions = new ArrayList<>(record.decisions());
        Move first = (Move) decisions.getFirst();
        decisions.set(0, new Move(first.tile(), first.rotation(), 0, 0, null, false)); // the corner is far from the first tile
        GameRecord broken = record.withDecisions(decisions);
        assertThrows(IllegalStateException.class, () -> GameReplay.play(broken, TestUserInterface.create(false)));
    }

    @Test
    @DisplayName("Text that is not a record is rejected")
    void testInvalidText() {
        assertThrows(IllegalArgumentException.class, () -> GameRecord.parse("not a replay"));
        assertThrows(IllegalArgumentException.class, () -> GameRecord.parse(GameRecord.FILE_HEADER + "\nplayers 2\n"));
        assertThrows(IllegalArgumentException.class, () -> GameRecord.parse(playRecordedGame(2, 1, 4L).toText() + "move Nothing UP 1 1 -\n"));
    }

    private static GameRecord playRecordedGame(int players, int hand, long seed) {
        GameSettings settings = new GameSettings();
        settings.setAIMoveDelay(0);
        settings.setGridWidth(SMALL_GRID);
        settings.setGridHeight(SMALL_GRID);
        settings.setTilesPerPlayer(hand);
        settings.setTileStackSeed(seed);
        for (int player = 0; player < players; player++) {
            settings.setPlayerComputerControlled(true, player);
        }
        StateExposingStateMachine machine = new StateExposingStateMachine(TestUserInterface.create(false),
                new RuleBasedAI(settings, new Random(seed)), settings, false);
        machine.getCurrentState().newRound(players);
        return machine.getRecorder().getRecord().orElseThrow();
    }
}
