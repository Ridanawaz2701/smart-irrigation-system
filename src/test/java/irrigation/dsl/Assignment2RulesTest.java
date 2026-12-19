package irrigation.dsl;

import static org.junit.jupiter.api.Assertions.*;

import irrigation.engine.RuleEvaluator;
import irrigation.model.TelemetryRecord;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Assignment 2 check: rules/assignment2.rules must contain at least 10 rules, parse without any
 * error, use every feature of the little language, and EACH rule must behave as intended.
 *
 * <p>Testing strategy for each rule: one reading where it must fire, and boundary readings
 * (just outside the condition) where it must NOT fire.
 */
class Assignment2RulesTest {

    private static List<Ast.Rule> rules;
    private static String ruleText;

    @BeforeAll
    static void load() throws IOException {
        // Maven runs tests with the project folder as working directory.
        ParseResult result = PolicyLoader.parse(Files.readString(Path.of("rules/assignment2.rules")));
        assertTrue(result.isClean(), "assignment2.rules has errors: " + result.errors());
        rules = result.rules();
        ruleText = rules.toString();
    }

    /** Does rule number n (1-based, in file order) fire for this reading? */
    private static boolean fires(int n, int moisture, int temperature) {
        TelemetryRecord reading = new TelemetryRecord("z", moisture, temperature, 0L);
        return RuleEvaluator.evaluate(rules.get(n - 1).condition(), reading);
    }

    // ---------------- the file as a whole ----------------

    @Test
    void hasAtLeastTenRules() {
        assertTrue(rules.size() >= 10, "need at least 10 rules, found " + rules.size());
        assertEquals(12, rules.size());
    }

    @Test
    void usesEveryFeatureOfTheLanguage() {
        for (String feature : List.of(" < ", " > ", "<=", ">=", "==", " AND ", " OR ", "IRRIGATE", "ALERT")) {
            assertTrue(ruleText.contains(feature), "feature not used in any rule: " + feature);
        }
        assertTrue(rules.stream().anyMatch(r -> r.condition() instanceof Ast.And a && a.left() instanceof Ast.Or),
                "no rule uses parentheses to put an OR inside an AND");
        assertTrue(rules.stream().anyMatch(r -> r.action() instanceof Ast.Irrigate));
        assertTrue(rules.stream().anyMatch(r -> r.action() instanceof Ast.Alert));
        assertTrue(rules.stream().anyMatch(r -> r.condition() instanceof Ast.Comparison), "a simple rule");
    }

    @Test
    void usesBothSensorFields() {
        assertTrue(ruleText.contains("moisture"));
        assertTrue(ruleText.contains("temperature"));
    }

    // ---------------- rule by rule ----------------

    @Test
    void r1_criticallyDry() {
        assertTrue(fires(1, 10, 25));
        assertTrue(fires(1, 19, 25));
        assertFalse(fires(1, 20, 25));
    }

    @Test
    void r2_dryBand() {
        assertTrue(fires(2, 20, 25));
        assertTrue(fires(2, 29, 25));
        assertFalse(fires(2, 19, 25));
        assertFalse(fires(2, 30, 25));
    }

    @Test
    void r3_slightlyDryBand() {
        assertTrue(fires(3, 30, 25));
        assertTrue(fires(3, 39, 25));
        assertFalse(fires(3, 29, 25));
        assertFalse(fires(3, 40, 25));
    }

    @Test
    void irrigationBandsDoNotOverlap() {
        for (int m = 0; m <= 100; m++) {
            int count = 0;
            for (int rule = 1; rule <= 3; rule++) {
                if (fires(rule, m, 25)) {
                    count++;
                }
            }
            assertTrue(count <= 1, "moisture " + m + " matched " + count + " band rules");
        }
        assertFalse(fires(1, 40, 25) || fires(2, 40, 25) || fires(3, 40, 25), "moisture 40+ needs no band irrigation");
    }

    @Test
    void r4_hotDayAndSoilNotWet() {
        assertTrue(fires(4, 30, 41));
        assertTrue(fires(4, 49, 41));
        assertFalse(fires(4, 30, 40));     // temperature boundary: > 40
        assertFalse(fires(4, 50, 41));     // moisture boundary: < 50
    }

    @Test
    void r5_heatWave() {
        assertTrue(fires(5, 45, 44));
        assertTrue(fires(5, 10, 60));
        assertFalse(fires(5, 46, 44));     // moisture boundary: <= 45
        assertFalse(fires(5, 45, 43));     // temperature boundary: >= 44
    }

    @Test
    void r6_veryDryAndWarm() {
        assertTrue(fires(6, 15, 36));
        assertFalse(fires(6, 15, 35));     // temperature boundary: > 35
        assertFalse(fires(6, 16, 36));     // moisture boundary: <= 15
    }

    @Test
    void r7_zeroMoisture() {
        assertTrue(fires(7, 0, 25));
        assertFalse(fires(7, 1, 25));
    }

    @Test
    void r8_heatWarning() {
        assertTrue(fires(8, 50, 46));
        assertFalse(fires(8, 50, 45));
    }

    @Test
    void r9_emergencyOr() {
        assertTrue(fires(9, 50, 46));      // only the temperature side is true
        assertTrue(fires(9, 9, 25));       // only the moisture side is true
        assertTrue(fires(9, 9, 46));       // both
        assertFalse(fires(9, 10, 45));     // neither (both boundaries)
    }

    @Test
    void r10_parenthesesOrInsideAnd() {
        assertTrue(fires(10, 59, 41));     // hot, moisture < 60
        assertTrue(fires(10, 24, 25));     // dry, moisture < 60
        assertFalse(fires(10, 60, 41));    // hot but moisture not < 60
        assertFalse(fires(10, 59, 40));    // neither hot nor dry enough
        assertFalse(fires(10, 30, 40));
    }

    @Test
    void r11_veryWet() {
        assertTrue(fires(11, 86, 25));
        assertFalse(fires(11, 85, 25));
    }

    @Test
    void r12_coolAndWet() {
        assertTrue(fires(12, 71, 24));
        assertFalse(fires(12, 71, 25));    // temperature boundary: < 25
        assertFalse(fires(12, 70, 24));    // moisture boundary: > 70
    }
}
