package carcassonne.multiplayer.relay;

/**
 * A player who asks to join with an invitation code. The host has to decide: the player is only let in if the words
 * match those that the player sees, because only then nobody sits between them.
 */
public final class Visit {
    private final int seat;
    private final String name;
    private final String words;
    private final Runnable approval;
    private final Runnable refusal;

    Visit(int seat, String name, String words, Runnable approval, Runnable refusal) {
        this.seat = seat;
        this.name = name;
        this.words = words;
        this.approval = approval;
        this.refusal = refusal;
    }

    /**
     * Gives the seat that the invitation is for.
     * @return the number of the player of the seat.
     */
    public int seat() {
        return seat;
    }

    /**
     * Gives the name that the player chose.
     * @return the clean name, empty if the player gave none.
     */
    public String name() {
        return name;
    }

    /**
     * Gives the words to compare with the words on the screen of the player.
     * @return three words, separated by spaces.
     */
    public String words() {
        return words;
    }

    /**
     * Lets the player in. Does nothing if the player is gone, or the request was decided already.
     */
    public void approve() {
        approval.run();
    }

    /**
     * Refuses the player and closes the connection. Does nothing if the request was decided already.
     */
    public void reject() {
        refusal.run();
    }
}
