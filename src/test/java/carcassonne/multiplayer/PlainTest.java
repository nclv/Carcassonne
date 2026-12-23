package carcassonne.multiplayer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class PlainTest {
    private static final String ATTACK = "\n<html><img src='http://example.invalid/x.png'>";

    @Test
    void noMarkupRemovesOnlyTheBrackets() {
        assertEquals("htmlimg src=x", Plain.noMarkup("<html><img src=x>"));
        assertEquals("a\nb", Plain.noMarkup("a\nb"));
    }

    @Test
    void lineIsOneLineWithoutMarkup() {
        String line = Plain.line("refused:" + ATTACK);
        assertFalse(line.contains("<") || line.contains(">") || line.contains("\n"), line);
        assertEquals("", Plain.line("<>"));
    }

    @Test
    void protocolExceptionNeverQuotesMarkupOrLineBreaks() {
        String message = new ProtocolException("Unknown event: " + ATTACK).getMessage();
        assertFalse(message.contains("<") || message.contains("\n"), message);
        String nested = new ProtocolException("wrapped" + ATTACK, new RuntimeException()).getMessage();
        assertFalse(nested.contains("<") || nested.contains("\n"), nested);
    }

    @Test
    void aTokenOfTheOtherSideCannotReachAnErrorMessageAsMarkup() {
        Fields fields = new Fields("command " + Wire.encode(ATTACK));
        fields.command();
        ProtocolException exception = assertThrows(ProtocolException.class, () -> fields.integer(0, 5));
        assertFalse(exception.getMessage().contains("<") || exception.getMessage().contains("\n"), exception.getMessage());
    }

    @Test
    void namesLoseMarkupAndInvisibleCharacters() {
        assertEquals("htmlbHi/b/html", Admission.cleanName("<html><b>Hi</b></html>"));
        assertEquals("Alice Bob", Admission.cleanName("Alice\n\u202E Bob"));
        assertEquals("", Admission.cleanName("<>"));
    }
}
