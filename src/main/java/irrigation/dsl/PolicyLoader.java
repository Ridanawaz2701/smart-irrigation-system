package irrigation.dsl;

import irrigation.parser.PolicyLexer;
import irrigation.parser.PolicyParser;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.antlr.v4.runtime.CharStreams;
import org.antlr.v4.runtime.CommonTokenStream;

/**
 * Entry point of the DSL: text in, rules out.
 *
 * <pre>
 *   text --PolicyLexer--> tokens --PolicyParser--> parse tree --AstBuilder--> AST (rules)
 * </pre>
 */
public final class PolicyLoader {

    private PolicyLoader() { }

    /**
     * Parses a policy text.
     *
     * <p>Precondition: source is non-null (it may be empty or contain mistakes).
     * <p>Postcondition: never throws because of bad policy text. The result contains
     * every rule that was valid, and one error message for each problem found.
     * If the text is perfectly valid, errors is empty.
     *
     * @param source the policy text
     * @return the valid rules and the error messages
     * @throws NullPointerException if source is null
     */
    public static ParseResult parse(String source) {
        Objects.requireNonNull(source, "source must not be null");
        CollectingErrorListener listener = new CollectingErrorListener();
        try {
            PolicyLexer lexer = new PolicyLexer(CharStreams.fromString(source));
            lexer.removeErrorListeners();            // do not print to the console
            lexer.addErrorListener(listener);

            PolicyParser parser = new PolicyParser(new CommonTokenStream(lexer));
            parser.removeErrorListeners();
            parser.addErrorListener(listener);

            PolicyParser.PolicyContext tree = parser.policy();   // ANTLR recovers from errors by itself

            AstBuilder builder = new AstBuilder();
            List<Ast.Rule> rules = builder.build(tree);

            List<String> errors = new ArrayList<>(listener.getErrors());
            errors.addAll(builder.getErrors());
            return new ParseResult(rules, errors);
        } catch (RuntimeException e) {
            // Last safety net: whatever happens, the main program must not crash.
            List<String> errors = new ArrayList<>(listener.getErrors());
            errors.add("internal parser problem: " + e);
            return new ParseResult(List.of(), errors);
        }
    }
}
