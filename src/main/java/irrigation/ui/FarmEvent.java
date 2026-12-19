package irrigation.ui;

import irrigation.dsl.Ast;
import irrigation.engine.EngineListener;
import irrigation.model.TelemetryRecord;
import java.util.Objects;

/**
 * One line of the dashboard's activity list: either a new reading, or a rule that fired.
 *
 * <p><b>Immutable:</b> a record whose parts are all immutable, so it can be handed from the
 * zone threads to the web threads without locks or copies.
 *
 * <p>Abstraction function: AF(reading, rule, outcome, threadName) = "the thread called
 * threadName received reading" when rule is null, otherwise "for reading, rule fired and its
 * action ended with outcome".
 *
 * <p>Representation invariant: reading and threadName are non-null; rule and outcome are
 * either both null or both non-null.
 *
 * @param reading    the sensor reading
 * @param rule       the rule that fired, or null if this event is the reading itself
 * @param outcome    what the action did, or null if this event is the reading itself
 * @param threadName the zone thread that produced the event
 */
public record FarmEvent(TelemetryRecord reading, Ast.Rule rule, EngineListener.Outcome outcome,
                        String threadName) {

    /**
     * Creates an event.
     *
     * @throws NullPointerException     if reading or threadName is null
     * @throws IllegalArgumentException if only one of rule and outcome is null
     */
    public FarmEvent {
        Objects.requireNonNull(reading, "reading");
        Objects.requireNonNull(threadName, "threadName");
        if ((rule == null) != (outcome == null)) {
            throw new IllegalArgumentException("rule and outcome must both be given or both be null");
        }
    }

    /**
     * Tells whether this event is a fired rule.
     *
     * @return true for a fired rule, false for a plain reading
     */
    public boolean isRule() {
        return rule != null;
    }
}
