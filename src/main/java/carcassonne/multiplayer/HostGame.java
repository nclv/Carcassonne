package carcassonne.multiplayer;

import carcassonne.control.ControllerFacade;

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
}
