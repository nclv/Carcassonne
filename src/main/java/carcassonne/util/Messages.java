package carcassonne.util;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.ResourceBundle;
import java.util.prefs.Preferences;

/**
 * The texts of the game in the language of the user. The texts are in the resource bundles
 * <code>carcassonne/util/Messages*.properties</code>: the plain file is English, <code>Messages_fr.properties</code> is
 * French. The language is chosen once at startup from the user preferences (or the language of the system), so classes
 * may keep their texts in constants. Without {@link #initialize()}, e.g. in tests and benchmarks, the language is
 * English.
 */
public final class Messages {
    /** The values of the language preference. The empty one follows the language of the system. */
    public static final List<Map.Entry<String, String>> LANGUAGES = List.of(Map.entry("", "System"), Map.entry("en", "English"),
            Map.entry("fr", "Fran\u00e7ais"));

    private static final String BASE_NAME = "carcassonne.util.Messages";
    private static final String PREFERENCE_KEY = "language";
    private static final String SYSTEM = "";
    private static final String FRENCH = "fr";
    private static final ResourceBundle.Control NO_FALLBACK = ResourceBundle.Control.getNoFallbackControl(ResourceBundle.Control.FORMAT_PROPERTIES);
    private static volatile Locale locale = Locale.ROOT;
    private static volatile ResourceBundle bundle = load(Locale.ROOT);
    private static volatile ResourceBundle english = bundle;

    private Messages() {
        // private constructor ensures non-instantiability!
    }

    /**
     * Reads the stored language.
     * @return the stored value of {@link #LANGUAGES}, the empty string if none is stored.
     */
    public static String loadPreference() {
        return Preferences.userNodeForPackage(Messages.class).get(PREFERENCE_KEY, SYSTEM);
    }

    /**
     * Stores the language for the next start.
     * @param language is one of the values of {@link #LANGUAGES}; unknown values mean the language of the system.
     */
    public static void savePreference(String language) {
        String value = LANGUAGES.stream().anyMatch(it -> it.getKey().equals(language)) ? language : SYSTEM;
        Preferences.userNodeForPackage(Messages.class).put(PREFERENCE_KEY, value);
    }

    /**
     * Chooses the language from the user preferences and, if the user chose one explicitly, makes it the default language
     * of the Java runtime, so the standard dialogs of Swing use it as well. Call it once, before any other class of the
     * user interface is used.
     */
    public static void initialize() {
        String preference = loadPreference();
        if (!SYSTEM.equals(preference)) {
            Locale.setDefault(Locale.forLanguageTag(preference));
        }
        use(Locale.getDefault());
    }

    /**
     * Chooses the language of the texts: French for the French locale, English for every other locale.
     * @param requested is the locale of the user.
     */
    public static void use(Locale requested) {
        locale = FRENCH.equals(requested.getLanguage()) ? Locale.FRENCH : Locale.ROOT;
        bundle = load(locale);
    }

    /**
     * Returns a text.
     * @param key is the key of the text in the resource bundle.
     * @return the text in the chosen language, or the English text if the language has none.
     */
    public static String get(String key) {
        return bundle.getString(key); // the French bundle falls back to the English one
    }

    /**
     * Tells whether there is a text for a key.
     * @param key is the key of the text in the resource bundle.
     * @return true if the English texts have the key.
     */
    public static boolean has(String key) {
        return english.containsKey(key);
    }

    /**
     * Returns a text with placeholders filled in, using the rules of {@link String#format(String, Object...)}.
     * @param key is the key of the text in the resource bundle.
     * @param arguments are the values for the placeholders.
     * @return the text.
     */
    public static String format(String key, Object... arguments) {
        return String.format(locale, get(key), arguments);
    }

    private static ResourceBundle load(Locale target) {
        return ResourceBundle.getBundle(BASE_NAME, target, NO_FALLBACK);
    }
}
