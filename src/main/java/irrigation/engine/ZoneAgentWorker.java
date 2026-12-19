package irrigation.engine;

import irrigation.model.TelemetryRecord;
import irrigation.model.ZoneState;

/**
 * The agent of one zone. Runs in its own thread: reads a sensor value, lets the
 * {@link PolicyEngine} evaluate the rules, waits a bit, repeats.
 *
 * <p>Several workers run at the same time and share one WaterTank and one ActionLog
 * (shared-memory concurrency model).
 */
public final class ZoneAgentWorker implements Runnable {

    private final ZoneState zone;
    private final SensorSimulator sensor;
    private final PolicyEngine engine;
    private final int readings;
    private final long delayMillis;

    /**
     * Creates a worker (it does nothing until it is run in a thread).
     *
     * <p>Precondition: readings &gt;= 0 and delayMillis &gt;= 0.
     *
     * @param zone        the zone to control
     * @param sensor      source of readings for that zone
     * @param engine      the rule engine for that zone
     * @param readings    how many readings to process before finishing
     * @param delayMillis pause between two readings, in milliseconds
     * @throws IllegalArgumentException if readings or delayMillis is negative
     */
    public ZoneAgentWorker(ZoneState zone, SensorSimulator sensor, PolicyEngine engine,
                           int readings, long delayMillis) {
        if (readings < 0 || delayMillis < 0) {
            throw new IllegalArgumentException("readings and delayMillis must not be negative");
        }
        this.zone = java.util.Objects.requireNonNull(zone);
        this.sensor = java.util.Objects.requireNonNull(sensor);
        this.engine = java.util.Objects.requireNonNull(engine);
        this.readings = readings;
        this.delayMillis = delayMillis;
    }

    /**
     * Processes the configured number of readings, then ends.
     *
     * <p>Postcondition: unless interrupted, exactly {@code readings} readings were
     * processed. If the thread is interrupted, it stops early and keeps the interrupt flag.
     */
    @Override
    public void run() {
        for (int i = 0; i < readings; i++) {
            TelemetryRecord reading = sensor.next(zone.getMoisture());
            engine.process(reading);
            try {
                Thread.sleep(delayMillis);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();   // keep the flag and stop
                return;
            }
        }
    }
}
