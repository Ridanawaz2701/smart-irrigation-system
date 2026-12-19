package irrigation.dsl;

import java.util.Objects;

/**
 * The Abstract Syntax Tree (AST) of a policy: the parsed rules as plain Java objects.
 * This is "code as data": the rules are not Java code, they are objects that the
 * engine walks and executes.
 *
 * <p>Everything here is immutable (records), and the trees are built bottom-up, so
 * a tree can never contain itself (no cycles). That fact is used in the termination
 * proof of {@code RuleEvaluator.evaluate}.
 *
 * <pre>
 *   Rule = IF Condition THEN Action
 *   Condition = Comparison | And(Condition, Condition) | Or(Condition, Condition)
 *   Action    = Irrigate(liters) | Alert(message)
 * </pre>
 */
public final class Ast {

    private Ast() { }

    /** A sensor value a rule can look at. */
    public enum Field {
        /** soil moisture in percent */
        MOISTURE("moisture"),
        /** air temperature in Celsius */
        TEMPERATURE("temperature");

        private final String text;

        Field(String text) {
            this.text = text;
        }

        /**
         * Finds the field with the given DSL keyword.
         *
         * @param text "moisture" or "temperature"
         * @return the matching field
         * @throws IllegalArgumentException if text is not a known field
         */
        public static Field fromText(String text) {
            for (Field f : values()) {
                if (f.text.equals(text)) {
                    return f;
                }
            }
            throw new IllegalArgumentException("unknown field: " + text);
        }

        /**
         * Returns the DSL keyword.
         *
         * @return the keyword, e.g. "moisture"
         */
        public String text() {
            return text;
        }
    }

    /** A comparison operator. */
    public enum Op {
        /** less than */
        LT("<"),
        /** greater than */
        GT(">"),
        /** less than or equal */
        LE("<="),
        /** greater than or equal */
        GE(">="),
        /** equal */
        EQ("==");

        private final String symbol;

        Op(String symbol) {
            this.symbol = symbol;
        }

        /**
         * Finds the operator with the given DSL symbol.
         *
         * @param symbol one of "&lt;", "&gt;", "&lt;=", "&gt;=", "=="
         * @return the matching operator
         * @throws IllegalArgumentException if symbol is not a known operator
         */
        public static Op fromSymbol(String symbol) {
            for (Op o : values()) {
                if (o.symbol.equals(symbol)) {
                    return o;
                }
            }
            throw new IllegalArgumentException("unknown operator: " + symbol);
        }

        /**
         * Applies the operator.
         *
         * <p>Postcondition: returns true exactly when "actual OP expected" holds.
         *
         * @param actual   left side (the sensor value)
         * @param expected right side (the number in the rule)
         * @return the result of the comparison
         */
        public boolean test(int actual, int expected) {
            switch (this) {
                case LT: return actual < expected;
                case GT: return actual > expected;
                case LE: return actual <= expected;
                case GE: return actual >= expected;
                case EQ: return actual == expected;
                default: throw new AssertionError("unreachable: " + this);
            }
        }

        /**
         * Returns the DSL symbol.
         *
         * @return the symbol, e.g. "&lt;="
         */
        public String symbol() {
            return symbol;
        }
    }

    // ---------------- conditions ----------------

    /** A condition of a rule: either a simple comparison or AND / OR of two conditions. */
    public interface Condition { }

    /**
     * A simple comparison such as {@code moisture < 30}. This is a LEAF of the tree.
     *
     * @param field which sensor value
     * @param op    the operator
     * @param value the number to compare with, 0 or more
     */
    public record Comparison(Field field, Op op, int value) implements Condition {
        /**
         * Creates a comparison.
         *
         * @throws NullPointerException     if field or op is null
         * @throws IllegalArgumentException if value is negative
         */
        public Comparison {
            Objects.requireNonNull(field, "field");
            Objects.requireNonNull(op, "op");
            if (value < 0) {
                throw new IllegalArgumentException("value must not be negative: " + value);
            }
        }

        @Override
        public String toString() {
            return field.text() + " " + op.symbol() + " " + value;
        }
    }

    /**
     * True when both sides are true.
     *
     * @param left  left condition
     * @param right right condition
     */
    public record And(Condition left, Condition right) implements Condition {
        /**
         * Creates an AND node.
         *
         * @throws NullPointerException if a side is null
         */
        public And {
            Objects.requireNonNull(left, "left");
            Objects.requireNonNull(right, "right");
        }

        @Override
        public String toString() {
            return "(" + left + " AND " + right + ")";
        }
    }

    /**
     * True when at least one side is true.
     *
     * @param left  left condition
     * @param right right condition
     */
    public record Or(Condition left, Condition right) implements Condition {
        /**
         * Creates an OR node.
         *
         * @throws NullPointerException if a side is null
         */
        public Or {
            Objects.requireNonNull(left, "left");
            Objects.requireNonNull(right, "right");
        }

        @Override
        public String toString() {
            return "(" + left + " OR " + right + ")";
        }
    }

    // ---------------- actions ----------------

    /** What the system does when a rule fires. */
    public interface Action { }

    /**
     * Give water to the zone.
     *
     * @param liters amount of water, 1..{@value #MAX_LITERS}
     */
    public record Irrigate(int liters) implements Action {
        /** Largest amount a single rule may order. */
        public static final int MAX_LITERS = 1000;

        /**
         * Creates an irrigate action.
         *
         * @throws IllegalArgumentException if liters is not in 1..1000
         */
        public Irrigate {
            if (liters < 1 || liters > MAX_LITERS) {
                throw new IllegalArgumentException("IRRIGATE amount must be 1.." + MAX_LITERS + ": " + liters);
            }
        }

        @Override
        public String toString() {
            return "IRRIGATE " + liters;
        }
    }

    /**
     * Write a warning to the log.
     *
     * @param message the warning text
     */
    public record Alert(String message) implements Action {
        /**
         * Creates an alert action.
         *
         * @throws NullPointerException if message is null
         */
        public Alert {
            Objects.requireNonNull(message, "message");
        }

        @Override
        public String toString() {
            return "ALERT \"" + message + "\"";
        }
    }

    // ---------------- rule ----------------

    /**
     * One rule: IF condition THEN action.
     *
     * @param condition when the rule fires
     * @param action    what happens when it fires
     * @param line      line number in the policy file (for messages), 1 or more
     */
    public record Rule(Condition condition, Action action, int line) {
        /**
         * Creates a rule.
         *
         * @throws NullPointerException if condition or action is null
         */
        public Rule {
            Objects.requireNonNull(condition, "condition");
            Objects.requireNonNull(action, "action");
        }

        @Override
        public String toString() {
            return "IF " + condition + " THEN " + action;
        }
    }
}
