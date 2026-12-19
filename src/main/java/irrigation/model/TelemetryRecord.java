package irrigation.model;

import java.util.Objects;

/**
 * One sensor reading from one farm zone (a data transfer object).
 *
 * <p><b>Immutable:</b> a Java {@code record} makes every field {@code private final}
 * and has no setters. All fields are immutable types (String, int, long), so no
 * defensive copying is needed here (compare {@link EventLog}, which holds a List).
 *
 * <p>Abstraction function: AF(zoneId, moisture, temperature, timestampMillis) =
 * "the reading taken in zone zoneId at time timestampMillis: soil moisture in
 * percent and air temperature in degrees Celsius".
 *
 * <p>Representation invariant: zoneId is non-null and non-empty;
 * {@value #MIN_MOISTURE} &lt;= moisture &lt;= {@value #MAX_MOISTURE};
 * {@value #MIN_TEMPERATURE} &lt;= temperature &lt;= {@value #MAX_TEMPERATURE}.
 *
 * <p>Rep exposure: none possible, every field is immutable.
 *
 * @param zoneId          name of the zone, e.g. "zone1"
 * @param moisture        soil moisture in percent
 * @param temperature     air temperature in degrees Celsius
 * @param timestampMillis time of the reading in milliseconds since 1970
 */
public record TelemetryRecord(String zoneId, int moisture, int temperature, long timestampMillis) {

    /** Lowest valid moisture value (percent). */
    public static final int MIN_MOISTURE = 0;
    /** Highest valid moisture value (percent). */
    public static final int MAX_MOISTURE = 100;
    /** Lowest valid temperature (Celsius). */
    public static final int MIN_TEMPERATURE = -30;
    /** Highest valid temperature (Celsius). */
    public static final int MAX_TEMPERATURE = 70;

    /**
     * Creates a reading.
     *
     * <p>Precondition: the representation invariant holds for the arguments.
     * <p>Postcondition: a new immutable record with exactly these values exists.
     *
     * @throws NullPointerException     if zoneId is null
     * @throws IllegalArgumentException if zoneId is empty or a value is out of range
     */
    public TelemetryRecord {
        Objects.requireNonNull(zoneId, "zoneId must not be null");
        if (zoneId.isEmpty()) {
            throw new IllegalArgumentException("zoneId must not be empty");
        }
        if (moisture < MIN_MOISTURE || moisture > MAX_MOISTURE) {
            throw new IllegalArgumentException("moisture out of range 0..100: " + moisture);
        }
        if (temperature < MIN_TEMPERATURE || temperature > MAX_TEMPERATURE) {
            throw new IllegalArgumentException("temperature out of range -30..70: " + temperature);
        }
    }
}
