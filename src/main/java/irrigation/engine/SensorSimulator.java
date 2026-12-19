package irrigation.engine;

import irrigation.model.TelemetryRecord;
import java.util.Random;

/**
 * Produces fake sensor readings for one zone (the "live data stream").
 * The soil dries a little with every reading, and the temperature jumps around.
 * A fixed seed makes a run repeatable.
 *
 * <p>Not thread-safe on purpose: each zone has its OWN simulator used by its OWN thread.
 */
public final class SensorSimulator {

    private final String zoneId;
    private final Random random;

    /**
     * Creates a simulator.
     *
     * @param zoneId the zone the readings belong to
     * @param seed   seed of the random generator
     * @throws NullPointerException if zoneId is null
     */
    public SensorSimulator(String zoneId, long seed) {
        this.zoneId = java.util.Objects.requireNonNull(zoneId);
        this.random = new Random(seed);
    }

    /**
     * Produces the next reading.
     *
     * <p>Precondition: 0 &lt;= currentMoisture &lt;= 100.
     * <p>Postcondition: moisture = currentMoisture minus 3..12 (but not below 0);
     * temperature is between 20 and 48.
     *
     * @param currentMoisture the zone's moisture before this reading
     * @return a valid reading for this simulator's zone
     */
    public TelemetryRecord next(int currentMoisture) {
        int drop = 3 + random.nextInt(10);
        int moisture = Math.max(0, currentMoisture - drop);
        int temperature = 20 + random.nextInt(29);
        return new TelemetryRecord(zoneId, moisture, temperature, System.currentTimeMillis());
    }
}
