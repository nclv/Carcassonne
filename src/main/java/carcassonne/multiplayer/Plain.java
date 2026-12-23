package carcassonne.multiplayer;

/**
 * Makes text that comes from another computer safe to show. Swing shows a text that starts with the html tag as a web
 * page, which can load images from any address, and a message dialog starts a new line at every line break, so a line
 * break followed by the tag is enough. Without angle brackets no text can start with a tag.
 */
public final class Plain {
    private Plain() {
        // static use only
    }

    /**
     * Removes the angle brackets, nothing else.
     * @param text is the text, from anywhere.
     * @return the text without markup.
     */
    public static String noMarkup(String text) {
        return text.replace("<", "").replace(">", "");
    }

    /**
     * Makes a text one short line without markup, control or invisible characters, see {@link Chat#clean}.
     * @param text is the text, from anywhere.
     * @return the clean line, empty if nothing is left.
     */
    public static String line(String text) {
        return Chat.clean(noMarkup(text)).orElse("");
    }
}
