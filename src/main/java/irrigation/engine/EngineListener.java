package irrigation.engine;

import irrigation.dsl.Ast;
import irrigation.model.TelemetryRecord;

/**
 * Is told what a {@link PolicyEngine} does, while it does it (observer pattern).
 * The dashboard uses this, so the engine does not need to know that a user interface exists.
 *
 * <p>Thread safety: the methods are called by the zone's worker thread. One listener may be
 * shared by several engines, so an implementation must be thread-safe. The engine holds no
 * lock while it calls a listener, so a listener cannot cause a deadlock in the engine.
 */
public interface EngineListener {

    /** What happened when the action of a fired rule was executed. */
    enum Outcome {
        /** IRRIGATE: the water was taken from the tank and given to the zone. */
        IRRIGATED,
        /** IRRIGATE: the tank did not hold enough water, so nothing changed. */
        SKIPPED,
        /** ALERT: the warning was logged. */
        ALERTED
    }

    /** A listener that ignores everything. */
    EngineListener NONE = new EngineListener() {
        @Override
        public void readingReceived(TelemetryRecord reading) { }

        @Override
        public void ruleFired(Ast.Rule rule, TelemetryRecord reading, Outcome outcome) { }
    };

    /**
     * Called once per reading, before any rule is checked.
     *
     * <p>Precondition: reading is non-null and was already applied to the zone.
     *
     * @param reading the new sensor reading
     */
    void readingReceived(TelemetryRecord reading);

    /**
     * Called once for each rule that fired, after its action was executed.
     *
     * <p>Precondition: all arguments are non-null.
     *
     * @param rule    the rule that fired
     * @param reading the reading that made it fire
     * @param outcome what the action did
     */
    void ruleFired(Ast.Rule rule, TelemetryRecord reading, Outcome outcome);
}
