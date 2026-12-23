package carcassonne.multiplayer;

import java.util.function.BooleanSupplier;

import carcassonne.control.ControllerFacade;
import carcassonne.control.GameUserInterface;

/**
 * What a {@link HostSession} needs from the game of the host.
 */
public interface HostGame {

    /**
     * Returns the view for one remote seat. Its requests only act in the turn of that seat.
     * @param seat is the number of the player of the seat.
     * @return the restricted view of the seat.
     */
    ControllerFacade remoteSeat(int seat);

    /**
     * Starts a new round.
     */
    void startRound();

    /**
     * A remote player left a seat while the game was running, or the connection broke. The game continues without a pause:
     * the implementation lets the computer play the seat from now on. It is called from a thread of the network.
     * @param seat is the number of the player of the seat.
     */
    default void seatLeft(int seat) {
        // nothing happens by default
    }

    /**
     * A remote player came back to a seat of a game that is running. The implementation reports the situation of the game
     * to the snapshot, then calls {@code attach} without any event in between, and gives the seat back to the player from
     * the next turn on. Until then the computer plays it. It is called from a thread of the network.
     * @param seat is the number of the player of the seat.
     * @param snapshot receives a report of the situation of the game, which {@code attach} then sends to the player.
     * @param attach sends the report and connects the live events of the game to the player. It returns false if the player
     * is gone again, and then nothing is handed back.
     */
    default void seatReturned(int seat, GameUserInterface snapshot, BooleanSupplier attach) {
        attach.getAsBoolean();
    }
}
