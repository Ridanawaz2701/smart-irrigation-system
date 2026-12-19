package irrigation.engine;

import irrigation.dsl.Ast;
import irrigation.model.ActionLog;
import irrigation.model.TelemetryRecord;
import irrigation.model.WaterTank;
import irrigation.model.ZoneState;
import java.util.List;

/**
 * The DSL execution engine for ONE zone: takes a reading, checks every rule, and
 * executes the actions of the rules that fire.
 *
 * <p>"Code as data": the rules are AST objects. This class interprets them at run time,
 * so changing the policy file changes the behaviour without changing any Java code.
 *
 * <p>Thread safety: one PolicyEngine is used by one worker thread only. Everything it
 * shares with other threads (the WaterTank and the ActionLog) is thread-safe, and the
 * list of rules is immutable.
 */
public final class PolicyEngine {

    private final List<Ast.Rule> rules;
    private final ZoneState zone;
    private final WaterTank tank;
    private final ActionLog log;
    private final EngineListener listener;

    /**
     * Creates an engine.
     *
     * <p>Postcondition: later changes to the given list do not affect the engine
     * (defensive copy).
     *
     * @param rules the policy rules
     * @param zone  the zone this engine controls
     * @param tank  the shared water tank
     * @param log   the shared log
     * @throws NullPointerException if an argument or a rule is null
     */
    public PolicyEngine(List<Ast.Rule> rules, ZoneState zone, WaterTank tank, ActionLog log) {
        this(rules, zone, tank, log, EngineListener.NONE);
    }

    /**
     * Creates an engine that also reports what it does to a listener.
     *
     * <p>Postcondition: later changes to the given list do not affect the engine
     * (defensive copy).
     *
     * @param rules    the policy rules
     * @param zone     the zone this engine controls
     * @param tank     the shared water tank
     * @param log      the shared log
     * @param listener is told about every reading and every rule that fires
     * @throws NullPointerException if an argument or a rule is null
     */
    public PolicyEngine(List<Ast.Rule> rules, ZoneState zone, WaterTank tank, ActionLog log,
                        EngineListener listener) {
        this.rules = List.copyOf(rules);
        this.zone = java.util.Objects.requireNonNull(zone);
        this.tank = java.util.Objects.requireNonNull(tank);
        this.log = java.util.Objects.requireNonNull(log);
        this.listener = java.util.Objects.requireNonNull(listener);
    }

    /**
     * Handles one reading: updates the zone, then runs every rule that fires.
     *
     * <p>Precondition: reading is for this engine's zone.
     * <p>Postcondition: the zone's moisture equals the reading; for each rule (in order)
     * whose condition is true, its action was executed and a message was logged.
     * IRRIGATE succeeds only if the tank had enough water; otherwise a "skipped" message
     * is logged and nothing else changes.
     *
     * @param reading the new sensor reading
     * @throws NullPointerException     if reading is null
     * @throws IllegalArgumentException if the reading belongs to another zone
     */
    public void process(TelemetryRecord reading) {
        zone.applyReading(reading);
        listener.readingReceived(reading);
        String prefix = reading.zoneId() + " [moisture=" + reading.moisture()
                + ", temp=" + reading.temperature() + "] ";
        for (Ast.Rule rule : rules) {
            if (RuleEvaluator.evaluate(rule.condition(), reading)) {
                EngineListener.Outcome outcome = execute(rule.action(), prefix);
                listener.ruleFired(rule, reading, outcome);
            }
        }
    }

    private EngineListener.Outcome execute(Ast.Action action, String prefix) {
        if (action instanceof Ast.Irrigate irrigate) {
            if (tank.tryDraw(irrigate.liters())) {
                zone.addWater(irrigate.liters());
                log.record(prefix + "-> IRRIGATE " + irrigate.liters() + " L done");
                return EngineListener.Outcome.IRRIGATED;
            } else {
                log.record(prefix + "-> IRRIGATE " + irrigate.liters() + " L SKIPPED (tank too low)");
                return EngineListener.Outcome.SKIPPED;
            }
        } else if (action instanceof Ast.Alert alert) {
            log.record(prefix + "-> ALERT: " + alert.message());
            return EngineListener.Outcome.ALERTED;
        } else {
            throw new IllegalArgumentException("unknown action type: " + action.getClass());
        }
    }
}
