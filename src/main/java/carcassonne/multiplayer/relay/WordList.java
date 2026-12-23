package carcassonne.multiplayer.relay;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * The 1024 words that invitation codes and verification words are made of: short, common, easy to spell and to say.
 * Each word carries ten bits.
 */
final class WordList {
    /** How many bits one word carries. */
    static final int BITS = 10;
    /** How many words there are. */
    static final int SIZE = 1 << BITS;
    private static final Pattern SHAPE = Pattern.compile("[a-z]{3,9}");
    private static final List<String> WORDS;
    private static final Map<String, Integer> INDEX = new HashMap<>();

    static {
        try (InputStream stream = WordList.class.getResourceAsStream("/carcassonne/multiplayer/words.txt")) {
            if (stream == null) {
                throw new IllegalStateException("The word list is missing.");
            }
            WORDS = List.of(new String(stream.readAllBytes(), StandardCharsets.UTF_8).split("\n"));
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
        if (WORDS.size() != SIZE) {
            throw new IllegalStateException("The word list has " + WORDS.size() + " words instead of " + SIZE + ".");
        }
        for (int i = 0; i < SIZE; i++) {
            String word = WORDS.get(i);
            if (!SHAPE.matcher(word).matches() || INDEX.put(word, i) != null) {
                throw new IllegalStateException("The word list has a word that is not valid or is there twice: " + word);
            }
        }
    }

    private WordList() {
        // static use only
    }

    /**
     * Gives a word.
     * @param index is the number of the word, from 0 to {@link #SIZE} - 1.
     * @return the word.
     */
    static String word(int index) {
        return WORDS.get(index);
    }

    /**
     * Finds a word.
     * @param word is the lowercase word.
     * @return its number, or -1 if it is not in the list.
     */
    static int indexOf(String word) {
        return INDEX.getOrDefault(word, -1);
    }
}
