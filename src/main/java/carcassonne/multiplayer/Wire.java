package carcassonne.multiplayer;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * The text format of one message: tokens separated by single spaces, without line breaks. A token holds letters,
 * digits, '.', '_' and '-' as they are; every other character is written as the percent-encoded bytes of its UTF-8
 * form, and the empty text is written as '~'. Lines come from the network, so the length of the line, the number of
 * tokens and the length of a token are limited, and every error is reported as a {@link ProtocolException}.
 */
final class Wire {
    /** The longest line that is accepted. */
    static final int MAX_LINE_LENGTH = 8_192;
    /** The most tokens a line may have. The longest message of the protocol has fewer than 40. */
    static final int MAX_TOKENS = 64;
    /** The longest token that is accepted, in characters of the escaped form. */
    static final int MAX_TOKEN_LENGTH = 3_072;
    private static final String EMPTY = "~";
    private static final String HEX = "0123456789ABCDEF";

    private Wire() {
        // private constructor ensures non-instantiability!
    }

    /**
     * Writes a line from its tokens.
     * @param tokens are the tokens, which are written with their string representation.
     * @return the line.
     */
    static String join(List<?> tokens) {
        StringBuilder line = new StringBuilder();
        for (Object token : tokens) {
            if (!line.isEmpty()) {
                line.append(' ');
            }
            line.append(encode(String.valueOf(token)));
        }
        return line.toString();
    }

    /**
     * Reads the tokens of a line.
     * @param line is the line without a line break.
     * @return the decoded tokens, at least one.
     * @throws ProtocolException if the line is too long, has too many tokens or is not well-formed.
     */
    static List<String> split(String line) {
        if (line == null || line.isEmpty()) {
            throw new ProtocolException("Empty line.");
        }
        if (line.length() > MAX_LINE_LENGTH) {
            throw new ProtocolException("The line is longer than " + MAX_LINE_LENGTH + " characters.");
        }
        List<String> tokens = new ArrayList<>();
        int start = 0;
        while (start <= line.length()) {
            int end = line.indexOf(' ', start);
            if (end < 0) {
                end = line.length();
            }
            if (tokens.size() == MAX_TOKENS) {
                throw new ProtocolException("The line has more than " + MAX_TOKENS + " tokens.");
            }
            if (end - start > MAX_TOKEN_LENGTH) {
                throw new ProtocolException("A token is longer than " + MAX_TOKEN_LENGTH + " characters.");
            }
            tokens.add(decode(line.substring(start, end)));
            start = end + 1;
        }
        return tokens;
    }

    static String encode(String text) {
        if (text.isEmpty()) {
            return EMPTY;
        }
        StringBuilder encoded = new StringBuilder();
        for (byte value : text.getBytes(StandardCharsets.UTF_8)) {
            char character = (char) (value & 0xFF);
            if (isPlain(character)) {
                encoded.append(character);
            } else {
                encoded.append('%').append(HEX.charAt(character >> 4)).append(HEX.charAt(character & 0xF));
            }
        }
        return encoded.toString();
    }

    static String decode(String token) {
        if (token.isEmpty()) {
            throw new ProtocolException("Empty token.");
        }
        if (EMPTY.equals(token)) {
            return "";
        }
        byte[] bytes = new byte[token.length()];
        int length = 0;
        for (int i = 0; i < token.length(); i++) {
            char character = token.charAt(i);
            if (character == '%') {
                if (i + 2 >= token.length()) {
                    throw new ProtocolException("Incomplete escape in a token.");
                }
                bytes[length++] = (byte) (digit(token.charAt(i + 1)) << 4 | digit(token.charAt(i + 2)));
                i += 2;
            } else if (isPlain(character)) {
                bytes[length++] = (byte) character;
            } else {
                throw new ProtocolException("Unescaped character in a token.");
            }
        }
        return new String(bytes, 0, length, StandardCharsets.UTF_8);
    }

    private static boolean isPlain(char character) {
        return character >= 'a' && character <= 'z' || character >= 'A' && character <= 'Z' || character >= '0' && character <= '9'
                || character == '.' || character == '_' || character == '-';
    }

    private static int digit(char character) {
        int value = HEX.indexOf(Character.toUpperCase(character));
        if (value < 0) {
            throw new ProtocolException("Invalid escape in a token.");
        }
        return value;
    }
}
