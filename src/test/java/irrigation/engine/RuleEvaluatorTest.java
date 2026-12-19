package irrigation.engine;

import static org.junit.jupiter.api.Assertions.*;

import irrigation.dsl.Ast;
import irrigation.model.TelemetryRecord;
import org.junit.jupiter.api.Test;

/**
 * Testing strategy for evaluate(condition, reading) (partitions)
 *
 * <p>condition shape: leaf (Comparison) | And | Or | nested (depth &gt;= 3)
 * <p>each operator at the BOUNDARY: value just below, equal to, and just above the number
 * <p>And: (true,true) (true,false) (false,true) (false,false)
 * <p>Or: same four combinations
 * <p>bad input: null arguments
 */
class RuleEvaluatorTest {

    private static final TelemetryRecord R = new TelemetryRecord("z", 30, 40, 0);   // moisture 30, temp 40

    private static Ast.Condition m(Ast.Op op, int v) {
        return new Ast.Comparison(Ast.Field.MOISTURE, op, v);
    }

    private static Ast.Condition t(Ast.Op op, int v) {
        return new Ast.Comparison(Ast.Field.TEMPERATURE, op, v);
    }

    @Test
    void lessThanBoundary() {
        assertFalse(RuleEvaluator.evaluate(m(Ast.Op.LT, 29), R));
        assertFalse(RuleEvaluator.evaluate(m(Ast.Op.LT, 30), R));
        assertTrue(RuleEvaluator.evaluate(m(Ast.Op.LT, 31), R));
    }

    @Test
    void lessOrEqualBoundary() {
        assertFalse(RuleEvaluator.evaluate(m(Ast.Op.LE, 29), R));
        assertTrue(RuleEvaluator.evaluate(m(Ast.Op.LE, 30), R));
        assertTrue(RuleEvaluator.evaluate(m(Ast.Op.LE, 31), R));
    }

    @Test
    void greaterThanBoundary() {
        assertTrue(RuleEvaluator.evaluate(m(Ast.Op.GT, 29), R));
        assertFalse(RuleEvaluator.evaluate(m(Ast.Op.GT, 30), R));
        assertFalse(RuleEvaluator.evaluate(m(Ast.Op.GT, 31), R));
    }

    @Test
    void greaterOrEqualBoundary() {
        assertTrue(RuleEvaluator.evaluate(m(Ast.Op.GE, 29), R));
        assertTrue(RuleEvaluator.evaluate(m(Ast.Op.GE, 30), R));
        assertFalse(RuleEvaluator.evaluate(m(Ast.Op.GE, 31), R));
    }

    @Test
    void equalsBoundary() {
        assertFalse(RuleEvaluator.evaluate(m(Ast.Op.EQ, 29), R));
        assertTrue(RuleEvaluator.evaluate(m(Ast.Op.EQ, 30), R));
        assertFalse(RuleEvaluator.evaluate(m(Ast.Op.EQ, 31), R));
    }

    @Test
    void usesTheRightField() {
        assertTrue(RuleEvaluator.evaluate(t(Ast.Op.EQ, 40), R));      // temperature is 40
        assertFalse(RuleEvaluator.evaluate(t(Ast.Op.EQ, 30), R));     // not the moisture value
    }

    @Test
    void andTruthTable() {
        Ast.Condition yes = m(Ast.Op.EQ, 30);
        Ast.Condition no = m(Ast.Op.EQ, 99);
        assertTrue(RuleEvaluator.evaluate(new Ast.And(yes, yes), R));
        assertFalse(RuleEvaluator.evaluate(new Ast.And(yes, no), R));
        assertFalse(RuleEvaluator.evaluate(new Ast.And(no, yes), R));
        assertFalse(RuleEvaluator.evaluate(new Ast.And(no, no), R));
    }

    @Test
    void orTruthTable() {
        Ast.Condition yes = m(Ast.Op.EQ, 30);
        Ast.Condition no = m(Ast.Op.EQ, 99);
        assertTrue(RuleEvaluator.evaluate(new Ast.Or(yes, yes), R));
        assertTrue(RuleEvaluator.evaluate(new Ast.Or(yes, no), R));
        assertTrue(RuleEvaluator.evaluate(new Ast.Or(no, yes), R));
        assertFalse(RuleEvaluator.evaluate(new Ast.Or(no, no), R));
    }

    @Test
    void deeplyNestedTree() {
        // ((no OR yes) AND (yes AND (no OR yes)))  -> true
        Ast.Condition yes = m(Ast.Op.EQ, 30);
        Ast.Condition no = m(Ast.Op.EQ, 99);
        Ast.Condition tree = new Ast.And(
                new Ast.Or(no, yes),
                new Ast.And(yes, new Ast.Or(no, yes)));
        assertTrue(RuleEvaluator.evaluate(tree, R));
        // change the deepest leaf so the whole tree becomes false
        Ast.Condition tree2 = new Ast.And(
                new Ast.Or(no, yes),
                new Ast.And(yes, new Ast.Or(no, no)));
        assertFalse(RuleEvaluator.evaluate(tree2, R));
    }

    @Test
    void veryDeepTreeStillTerminates() {
        Ast.Condition c = m(Ast.Op.EQ, 30);
        for (int i = 0; i < 500; i++) {
            c = new Ast.And(c, m(Ast.Op.GE, 0));
        }
        assertTrue(RuleEvaluator.evaluate(c, R));
    }

    @Test
    void nullArgumentsRejected() {
        assertThrows(NullPointerException.class, () -> RuleEvaluator.evaluate(null, R));
        assertThrows(NullPointerException.class, () -> RuleEvaluator.evaluate(m(Ast.Op.EQ, 1), null));
    }
}
