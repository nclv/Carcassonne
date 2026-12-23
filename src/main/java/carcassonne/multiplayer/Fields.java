package carcassonne.multiplayer;

import java.util.List;

/**
 * Reads the tokens of one line one after the other and checks each against its allowed range. Every violation is a
 * {@link ProtocolException}, so a decoder never needs to trust the sender.
 */
final class Fields {
    private final List<String> tokens;
    private int position;

    Fields(String line) {
        tokens = Wire.split(line);
    }

    /** Reads the first token, which names the message. */
    String command() {
        if (position != 0) {
            throw new IllegalStateException("The command is the first token.");
        }
        position = 1;
        return tokens.get(0);
    }

    int integer(int minimum, int maximum) {
        String token = next();
        try {
            int value = Integer.parseInt(token);
            if (value < minimum || value > maximum) {
                throw new ProtocolException("The number " + value + " is not between " + minimum + " and " + maximum + ".");
            }
            return value;
        } catch (NumberFormatException exception) {
            throw new ProtocolException("Not a number: " + shorten(token), exception);
        }
    }

    boolean bool() {
        String token = next();
        return switch (token) {
            case "true" -> true;
            case "false" -> false;
            default -> throw new ProtocolException("Not a truth value: " + shorten(token));
        };
    }

    <E extends Enum<E>> E enumeration(Class<E> type) {
        String token = next();
        try {
            return Enum.valueOf(type, token);
        } catch (IllegalArgumentException exception) {
            throw new ProtocolException("Not a " + type.getSimpleName() + ": " + shorten(token), exception);
        }
    }

    String text(int minimumLength, int maximumLength) {
        String token = next();
        if (token.length() < minimumLength || token.length() > maximumLength) {
            throw new ProtocolException("The text must have " + minimumLength + " to " + maximumLength + " characters.");
        }
        return token;
    }

    /** Tells how many tokens are left. */
    int remaining() {
        return tokens.size() - position;
    }

    /** Checks that the message has no tokens left. */
    void finish() {
        if (position != tokens.size()) {
            throw new ProtocolException("The message has " + (tokens.size() - position) + " tokens too many.");
        }
    }

    private String next() {
        if (position >= tokens.size()) {
            throw new ProtocolException("The message is too short.");
        }
        return tokens.get(position++);
    }

    private static String shorten(String token) {
        return token.length() <= 20 ? token : token.substring(0, 20) + "...";
    }
}
