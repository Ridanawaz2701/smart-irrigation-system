package irrigation.dsl;

import java.util.List;

/**
 * The outcome of parsing a policy text: the valid rules AND the error messages.
 * A policy with mistakes still produces a result (no exception), so the program can
 * report the problems and continue.
 *
 * <p>Immutable: both lists are copied with {@code List.copyOf}, which creates an
 * unmodifiable copy (defensive copy), and records have no setters.
 *
 * @param rules  the rules that parsed correctly, in file order
 * @param errors human-readable problems found, in the order found
 */
public record ParseResult(List<Ast.Rule> rules, List<String> errors) {

    /**
     * Creates a result.
     *
     * <p>Postcondition: later changes to the given lists do not affect this result.
     *
     * @throws NullPointerException if a list or an element is null
     */
    public ParseResult {
        rules = List.copyOf(rules);
        errors = List.copyOf(errors);
    }

    /**
     * Tells whether the policy was completely correct.
     *
     * @return true if there are no errors
     */
    public boolean isClean() {
        return errors.isEmpty();
    }
}
