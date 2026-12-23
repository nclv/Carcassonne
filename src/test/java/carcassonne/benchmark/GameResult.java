package carcassonne.benchmark;

import java.util.List;

/**
 * Outcome of one simulated game.
 * @param gameIndex is the index of the game within the benchmark.
 * @param seats are the results per seat in seating order, empty if the game failed.
 * @param tilesPlaced is the number of tiles that were placed during the game.
 * @param error is the failure description, or null if the game finished normally.
 */
public record GameResult(int gameIndex, List<SeatResult> seats, int tilesPlaced, String error) {

    /**
     * Result of one seat of one game.
     * @param gameIndex is the index of the game within the benchmark.
     * @param seat is the player number, which is also the turn order.
     * @param contestant is the name of the AI that played this seat.
     * @param score is the final score.
     * @param castle is the share of the score that came from castles.
     * @param road is the share of the score that came from roads.
     * @param monastery is the share of the score that came from monasteries.
     * @param fields is the share of the score that came from fields.
     * @param winShare is 1 for a sole winner, 1/n for an n-way tie and 0 otherwise.
     * @param thinkNanos is the time the AI spent calculating its moves.
     * @param moves is the number of moves the AI calculated.
     */
    public record SeatResult(int gameIndex, int seat, String contestant, int score, int castle, int road, int monastery, int fields, double winShare,
            long thinkNanos, int moves) {
    }

    /**
     * Creates the result of a failed game.
     * @param gameIndex is the index of the game within the benchmark.
     * @param error is the failure description.
     * @return the result without seats.
     */
    public static GameResult failed(int gameIndex, String error) {
        return new GameResult(gameIndex, List.of(), 0, error);
    }

    /**
     * Checks whether the game finished normally.
     * @return true if it did.
     */
    public boolean isSuccessful() {
        return error == null;
    }
}
