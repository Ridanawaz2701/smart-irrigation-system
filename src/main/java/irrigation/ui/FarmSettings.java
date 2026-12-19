package irrigation.ui;

/**
 * The choices a user makes before starting a run (immutable).
 *
 * <p>Representation invariant: {@value #MIN_TANK} &lt;= tankLiters &lt;= {@value #MAX_TANK};
 * 1 &lt;= readingsPerZone &lt;= {@value #MAX_READINGS}; 0 &lt;= delayMillis &lt;= {@value #MAX_DELAY}.
 *
 * @param tankLiters      size of the shared tank in liters
 * @param readingsPerZone how many readings every zone handles
 * @param delayMillis     pause between two readings of a zone, in milliseconds
 * @param seed            seed of the simulated weather; the same seed gives the same sensor noise
 */
public record FarmSettings(int tankLiters, int readingsPerZone, long delayMillis, long seed) {

    /** Smallest tank that can be chosen. */
    public static final int MIN_TANK = 10;
    /** Largest tank that can be chosen. */
    public static final int MAX_TANK = 1000;
    /** Most readings per zone. */
    public static final int MAX_READINGS = 50;
    /** Longest pause between two readings. */
    public static final int MAX_DELAY = 5000;
    /** The seed that the console program uses. */
    public static final long CONSOLE_SEED = 1000L;

    /**
     * Creates the settings.
     *
     * @throws IllegalArgumentException if a value is out of range
     */
    public FarmSettings {
        if (tankLiters < MIN_TANK || tankLiters > MAX_TANK) {
            throw new IllegalArgumentException("Tank size must be " + MIN_TANK + " to " + MAX_TANK + " L.");
        }
        if (readingsPerZone < 1 || readingsPerZone > MAX_READINGS) {
            throw new IllegalArgumentException("Readings per zone must be 1 to " + MAX_READINGS + ".");
        }
        if (delayMillis < 0 || delayMillis > MAX_DELAY) {
            throw new IllegalArgumentException("Delay must be 0 to " + MAX_DELAY + " ms.");
        }
    }
}
