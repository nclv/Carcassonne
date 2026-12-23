package carcassonne.multiplayer.relay;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * The short code of an invitation: three words, for example {@code amber-fox-river}. It is easy to say, to remember and
 * to type. It only lets the player find the game: the host still has to let the player in, after both have compared the
 * words of {@link Verification}. So a guessed or leaked code is not enough to get in.
 */
public final class InviteCode {
    /** How many words a code has. */
    public static final int WORDS = 3;

    private InviteCode() {
        // static use only
    }

    /**
     * Makes a new random code.
     * @param random is the source of randomness.
     * @return the code, in the form that {@link #parse} gives back.
     */
    public static String random(SecureRandom random) {
        List<String> words = new ArrayList<>();
        for (int i = 0; i < WORDS; i++) {
            words.add(WordList.word(random.nextInt(WordList.SIZE)));
        }
        return String.join("-", words);
    }

    /**
     * Reads a code that somebody typed or pasted: capital letters, spaces, commas and other separators between the words
     * are fine.
     * @param text is the code as typed.
     * @return the code in its standard form, empty if it is not a code.
     */
    public static Optional<String> parse(String text) {
        if (text == null || text.length() > 100) {
            return Optional.empty();
        }
        String[] words = text.strip().toLowerCase(Locale.ROOT).split("[^a-z]+");
        if (words.length != WORDS) {
            return Optional.empty();
        }
        for (String word : words) {
            if (WordList.indexOf(word) < 0) {
                return Optional.empty();
            }
        }
        return Optional.of(String.join("-", words));
    }
}
