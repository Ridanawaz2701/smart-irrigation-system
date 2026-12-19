package irrigation.dsl;

import java.util.ArrayList;
import java.util.List;
import org.antlr.v4.runtime.BaseErrorListener;
import org.antlr.v4.runtime.RecognitionException;
import org.antlr.v4.runtime.Recognizer;

/**
 * Collects ANTLR syntax errors into a list instead of printing them to the console.
 * This is the first half of "recover gracefully": errors become data, not crashes.
 */
final class CollectingErrorListener extends BaseErrorListener {

    private final List<String> errors = new ArrayList<>();

    @Override
    public void syntaxError(Recognizer<?, ?> recognizer, Object offendingSymbol, int line,
                            int charPositionInLine, String msg, RecognitionException e) {
        errors.add("syntax error at line " + line + ":" + charPositionInLine + " - " + msg);
    }

    /**
     * Returns the errors collected so far.
     *
     * @return a copy of the error messages
     */
    List<String> getErrors() {
        return new ArrayList<>(errors);
    }
}
