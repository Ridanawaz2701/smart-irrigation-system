package irrigation.engine;

import irrigation.dsl.Ast;
import irrigation.model.TelemetryRecord;

/**
 * Decides whether a rule condition is true for one sensor reading.
 * The condition is a TREE, so the algorithm is RECURSIVE (decision-tree evaluation).
 *
 * <p>Example: {@code moisture < 30 OR (temperature > 40 AND moisture < 50)}
 * <pre>
 *            OR
 *           /  \
 *   moisture<30  AND
 *               /   \
 *    temperature>40  moisture<50
 * </pre>
 */
public final class RuleEvaluator {

    private RuleEvaluator() { }

    /**
     * Evaluates a condition tree for one reading.
     *
     * <p>Precondition: condition and reading are non-null, and condition is a finite tree
     * (always true for conditions built by the parser, because they are immutable and built
     * bottom-up).
     * <p>Postcondition: the result is true exactly when the condition holds for the reading:
     * <ul>
     *   <li>Comparison: sensor value OP number</li>
     *   <li>And(l, r): evaluate(l) AND evaluate(r)</li>
     *   <li>Or(l, r): evaluate(l) OR evaluate(r)</li>
     * </ul>
     *
     * <p><b>Base case:</b> a {@code Comparison} (a leaf) is answered directly, with no
     * recursive call.
     * <p><b>Recursive case:</b> And / Or call this method on their two children.
     * <p><b>Termination proof:</b> every recursive call is made on a child, which is a
     * strictly smaller (shallower) tree than its parent. The tree is finite, so its depth is
     * a natural number d &gt;= 0. A tree of depth 0 is a leaf (base case, stops). A tree of
     * depth d &gt; 0 only calls itself on trees of depth &lt; d. A natural number cannot
     * decrease forever, so the recursion always stops after at most d + 1 nested calls.
     *
     * @param condition the condition tree
     * @param reading   the sensor reading
     * @return whether the condition is true for the reading
     * @throws NullPointerException     if an argument is null
     * @throws IllegalArgumentException if the condition is of an unknown kind
     */
    public static boolean evaluate(Ast.Condition condition, TelemetryRecord reading) {
        if (condition == null || reading == null) {
            throw new NullPointerException("condition and reading must not be null");
        }
        if (condition instanceof Ast.Comparison c) {                 // BASE CASE
            int actual = (c.field() == Ast.Field.MOISTURE) ? reading.moisture() : reading.temperature();
            return c.op().test(actual, c.value());
        }
        if (condition instanceof Ast.And a) {                        // RECURSIVE CASE
            return evaluate(a.left(), reading) && evaluate(a.right(), reading);
        }
        if (condition instanceof Ast.Or o) {                         // RECURSIVE CASE
            return evaluate(o.left(), reading) || evaluate(o.right(), reading);
        }
        throw new IllegalArgumentException("unknown condition type: " + condition.getClass());
    }
}
