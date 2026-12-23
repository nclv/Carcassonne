package carcassonne.multiplayer;

import java.util.Optional;

/**
 * The text messages that the players of a game send to each other. A message is a single line of plain text. The host
 * decides who sent it, so a player cannot write in the name of another one, and it cleans every text before it passes
 * it on.
 */
public final class Chat {
    /** The sender number of messages that the host writes. */
    public static final int HOST = -2;
    /** The sender number of messages that the game writes, for example that a player left. */
    public static final int GAME = -1;
    /** The longest message in characters. Longer texts are cut. */
    public static final int MAX_LENGTH = 200;
    /** The longest text that is read from the network, before it is cleaned. */
    static final int MAX_RAW_LENGTH = 1_000;

    private Chat() {
        // static use only
    }

    /**
     * Cleans a text so that it is safe to show: control characters, characters that change the direction or the look of the
     * text, unassigned and private characters are removed, every run of spaces becomes one space, the ends are trimmed and
     * the length is limited.
     * @param text is the text, from anywhere.
     * @return the clean text, empty if nothing is left.
     */
    public static Optional<String> clean(String text) {
        if (text == null) {
            return Optional.empty();
        }
        StringBuilder result = new StringBuilder();
        boolean space = true; // a leading space is dropped
        int characters = 0;
        for (int i = 0; i < text.length() && characters < MAX_LENGTH;) {
            int codePoint = text.codePointAt(i);
            i += Character.charCount(codePoint);
            if (Character.isWhitespace(codePoint) || Character.isSpaceChar(codePoint)) {
                if (!space) {
                    result.append(' ');
                    characters++;
                    space = true;
                }
            } else if (isShown(codePoint)) {
                result.appendCodePoint(codePoint);
                characters++;
                space = false;
            }
        }
        String clean = result.toString().strip();
        return clean.isEmpty() ? Optional.empty() : Optional.of(clean);
    }

    /**
     * Tells whether a sender number is valid: a seat, the host or the game.
     * @param sender is the number.
     * @param seats is the number of seats of the game.
     * @return true if it is valid.
     */
    public static boolean isSender(int sender, int seats) {
        return sender >= HOST && sender < seats;
    }

    private static boolean isShown(int codePoint) {
        return switch (Character.getType(codePoint)) {
            case Character.CONTROL, Character.FORMAT, Character.UNASSIGNED, Character.PRIVATE_USE, Character.SURROGATE -> false;
            default -> true;
        };
    }
}
