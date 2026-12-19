package irrigation.dsl;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Testing strategy (black-box, by partitions of the INPUT TEXT)
 *
 * <p>text: empty | only comments/whitespace | one valid rule | several valid rules
 * <p>condition shape: single comparison | AND | OR | AND+OR mixed (precedence) | parentheses | deeply nested
 * <p>operators: each of  &lt;  &gt;  &lt;=  &gt;=  ==
 * <p>action: IRRIGATE | ALERT
 * <p>errors: missing semicolon | missing number | bad character | unknown word | IRRIGATE 0 (semantic) |
 * only garbage | mix of good and bad statements (recovery)
 *
 * <p>We compare the AST by its toString() form, e.g. "IF (a AND b) THEN IRRIGATE 5".
 */
class PolicyLoaderTest {

    private static List<String> asText(ParseResult r) {
        return r.rules().stream().map(Object::toString).toList();
    }

    // ---------- valid input ----------

    @Test
    void emptyTextGivesNoRulesAndNoErrors() {
        ParseResult r = PolicyLoader.parse("");
        assertTrue(r.rules().isEmpty());
        assertTrue(r.isClean());
    }

    @Test
    void onlyCommentsAndWhitespace() {
        ParseResult r = PolicyLoader.parse("# hello\n\n   \n# another\n");
        assertTrue(r.rules().isEmpty());
        assertTrue(r.isClean());
    }

    @Test
    void singleRule() {
        ParseResult r = PolicyLoader.parse("IF moisture < 30 THEN IRRIGATE 20;");
        assertTrue(r.isClean());
        assertEquals(List.of("IF moisture < 30 THEN IRRIGATE 20"), asText(r));
    }

    @Test
    void allOperators() {
        ParseResult r = PolicyLoader.parse(
                "IF moisture < 1 THEN IRRIGATE 1;\n"
              + "IF moisture > 2 THEN IRRIGATE 1;\n"
              + "IF moisture <= 3 THEN IRRIGATE 1;\n"
              + "IF moisture >= 4 THEN IRRIGATE 1;\n"
              + "IF moisture == 5 THEN IRRIGATE 1;\n");
        assertTrue(r.isClean());
        assertEquals(List.of(
                "IF moisture < 1 THEN IRRIGATE 1",
                "IF moisture > 2 THEN IRRIGATE 1",
                "IF moisture <= 3 THEN IRRIGATE 1",
                "IF moisture >= 4 THEN IRRIGATE 1",
                "IF moisture == 5 THEN IRRIGATE 1"), asText(r));
    }

    @Test
    void alertActionKeepsItsText() {
        ParseResult r = PolicyLoader.parse("IF temperature > 40 THEN ALERT \"too hot!\";");
        assertTrue(r.isClean());
        assertEquals(List.of("IF temperature > 40 THEN ALERT \"too hot!\""), asText(r));
    }

    @Test
    void andBindsTighterThanOr() {
        // a OR b AND c   must be   a OR (b AND c)
        ParseResult r = PolicyLoader.parse(
                "IF moisture < 10 OR temperature > 40 AND moisture < 50 THEN IRRIGATE 5;");
        assertEquals(List.of("IF (moisture < 10 OR (temperature > 40 AND moisture < 50)) THEN IRRIGATE 5"),
                asText(r));
    }

    @Test
    void parenthesesChangeTheTree() {
        ParseResult r = PolicyLoader.parse(
                "IF (moisture < 10 OR temperature > 40) AND moisture < 50 THEN IRRIGATE 5;");
        assertEquals(List.of("IF ((moisture < 10 OR temperature > 40) AND moisture < 50) THEN IRRIGATE 5"),
                asText(r));
    }

    @Test
    void andAndOrAreLeftAssociative() {
        ParseResult r = PolicyLoader.parse("IF moisture < 1 AND moisture < 2 AND moisture < 3 THEN IRRIGATE 1;");
        assertEquals(List.of("IF ((moisture < 1 AND moisture < 2) AND moisture < 3) THEN IRRIGATE 1"), asText(r));
    }

    @Test
    void astNodesHaveTheExpectedTypes() {
        Ast.Rule rule = PolicyLoader.parse("IF moisture < 10 AND temperature > 40 THEN IRRIGATE 7;")
                .rules().get(0);
        Ast.And and = assertInstanceOf(Ast.And.class, rule.condition());
        Ast.Comparison left = assertInstanceOf(Ast.Comparison.class, and.left());
        assertEquals(Ast.Field.MOISTURE, left.field());
        assertEquals(Ast.Op.LT, left.op());
        assertEquals(10, left.value());
        assertEquals(new Ast.Irrigate(7), rule.action());
        assertEquals(1, rule.line());
    }

    @Test
    void ruleLineNumbersAreRecorded() {
        ParseResult r = PolicyLoader.parse("# c\n\nIF moisture < 1 THEN IRRIGATE 1;\nIF moisture < 2 THEN IRRIGATE 1;");
        assertEquals(3, r.rules().get(0).line());
        assertEquals(4, r.rules().get(1).line());
    }

    // ---------- invalid input: error recovery ----------

    @Test
    void missingSemicolonSkipsOnlyThatRule() {
        ParseResult r = PolicyLoader.parse(
                "IF moisture < 1 THEN IRRIGATE 1\n"
              + "IF moisture < 2 THEN IRRIGATE 2;");
        assertFalse(r.isClean());
        assertEquals(List.of("IF moisture < 2 THEN IRRIGATE 2"), asText(r));
    }

    @Test
    void missingNumberSkipsOnlyThatRule() {
        ParseResult r = PolicyLoader.parse(
                "IF moisture < THEN IRRIGATE 1;\n"
              + "IF moisture < 2 THEN IRRIGATE 2;");
        assertFalse(r.isClean());
        assertEquals(List.of("IF moisture < 2 THEN IRRIGATE 2"), asText(r));
    }

    @Test
    void badCharacterIsAnError() {
        ParseResult r = PolicyLoader.parse("IF moisture @ 10 THEN IRRIGATE 1;\nIF moisture < 2 THEN IRRIGATE 2;");
        assertFalse(r.isClean());
        assertEquals(List.of("IF moisture < 2 THEN IRRIGATE 2"), asText(r));
    }

    @Test
    void semanticErrorIrrigateZero() {
        ParseResult r = PolicyLoader.parse("IF moisture < 1 THEN IRRIGATE 0;\nIF moisture < 2 THEN IRRIGATE 2;");
        assertEquals(1, r.errors().size());
        assertTrue(r.errors().get(0).contains("line 1"));
        assertEquals(List.of("IF moisture < 2 THEN IRRIGATE 2"), asText(r));
    }

    @Test
    void numberTooBigForAnIntIsAnErrorNotACrash() {
        ParseResult r = PolicyLoader.parse("IF moisture < 99999999999 THEN IRRIGATE 1;\nIF moisture < 2 THEN IRRIGATE 2;");
        assertFalse(r.isClean());
        assertEquals(List.of("IF moisture < 2 THEN IRRIGATE 2"), asText(r));
    }

    @Test
    void onlyGarbageNeverThrows() {
        ParseResult r = PolicyLoader.parse("hello world @@@ ;;; ((( IF");
        assertTrue(r.rules().isEmpty());
        assertFalse(r.isClean());
    }

    @Test
    void unterminatedStringNeverThrows() {
        ParseResult r = PolicyLoader.parse("IF moisture < 1 THEN ALERT \"oops;\nIF moisture < 2 THEN IRRIGATE 2;");
        assertFalse(r.isClean());
    }

    @Test
    void errorMessagesContainTheLineNumber() {
        ParseResult r = PolicyLoader.parse("IF moisture < 1 THEN IRRIGATE 1;\nIF moisture THEN IRRIGATE 1;");
        assertTrue(r.errors().get(0).contains("line 2"), r.errors().get(0));
    }

    @Test
    void nullTextIsAProgrammingError() {
        assertThrows(NullPointerException.class, () -> PolicyLoader.parse(null));
    }

    @Test
    void resultListsAreUnmodifiable() {
        ParseResult r = PolicyLoader.parse("IF moisture < 1 THEN IRRIGATE 1;");
        assertThrows(UnsupportedOperationException.class, () -> r.rules().clear());
        assertThrows(UnsupportedOperationException.class, () -> r.errors().add("x"));
    }
}
