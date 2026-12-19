package irrigation.model;

import java.util.ArrayList;
import java.util.List;

/**
 * Abstract data type (ADT): the current state of ONE farm zone. It is mutable.
 *
 * <p>Abstraction function: AF(zoneId, moisture, totalLiters, history) =
 * "the farm zone called zoneId, whose soil is moisture percent wet right now,
 * which has received totalLiters of irrigation water so far, and whose last
 * readings (oldest first) were history".
 *
 * <p>Representation invariant:
 * <ul>
 *   <li>zoneId is non-null and non-empty</li>
 *   <li>0 &lt;= moisture &lt;= 100</li>
 *   <li>totalLiters &gt;= 0</li>
 *   <li>history is non-null, has at most {@value #MAX_HISTORY} elements and every
 *       element is between 0 and 100</li>
 * </ul>
 *
 * <p>Rep exposure safety: zoneId is an immutable String; the ints are values; the
 * mutable list {@code history} is private and is never returned or stored by
 * reference ({@link #getHistory()} returns a copy).
 *
 * <p>Thread safety: every public method is {@code synchronized}, so all accesses to
 * the fields happen while holding this object's lock.
 *
 * <p>Every public method calls {@code assert checkRep();} at its start and end.
 * Assertions must be enabled (run with {@code -ea}; Maven tests already do that).
 */
public final class ZoneState {

    /** How many recent moisture readings are remembered. */
    public static final int MAX_HISTORY = 5;

    private final String zoneId;
    private int moisture;
    private int totalLiters;
    private final List<Integer> history = new ArrayList<>();

    /**
     * Creates a zone with no irrigation done yet and an empty history.
     *
     * <p>Precondition: zoneId is non-empty and 0 &lt;= initialMoisture &lt;= 100.
     * <p>Postcondition: getMoisture() == initialMoisture, getTotalLiters() == 0 and
     * getHistory() is empty.
     *
     * @param zoneId          name of the zone
     * @param initialMoisture starting soil moisture in percent
     * @throws NullPointerException     if zoneId is null
     * @throws IllegalArgumentException if zoneId is empty or initialMoisture is out of range
     */
    public ZoneState(String zoneId, int initialMoisture) {
        if (zoneId == null) {
            throw new NullPointerException("zoneId must not be null");
        }
        if (zoneId.isEmpty()) {
            throw new IllegalArgumentException("zoneId must not be empty");
        }
        if (initialMoisture < 0 || initialMoisture > 100) {
            throw new IllegalArgumentException("initialMoisture out of range 0..100: " + initialMoisture);
        }
        this.zoneId = zoneId;
        this.moisture = initialMoisture;
        this.totalLiters = 0;
        assert checkRep();
    }

    /**
     * Records a new sensor reading for this zone.
     *
     * <p>Precondition: reading is non-null and reading.zoneId() equals this zone's id.
     * <p>Postcondition: getMoisture() == reading.moisture(); the reading's moisture is
     * the newest element of the history; if the history had {@value #MAX_HISTORY}
     * elements the oldest one was dropped; totalLiters is unchanged.
     *
     * @param reading the new reading
     * @throws NullPointerException     if reading is null
     * @throws IllegalArgumentException if the reading belongs to another zone
     */
    public synchronized void applyReading(TelemetryRecord reading) {
        assert checkRep();
        if (reading == null) {
            throw new NullPointerException("reading must not be null");
        }
        if (!reading.zoneId().equals(zoneId)) {
            throw new IllegalArgumentException(
                    "reading is for " + reading.zoneId() + " but this zone is " + zoneId);
        }
        moisture = reading.moisture();
        history.add(reading.moisture());
        if (history.size() > MAX_HISTORY) {
            history.remove(0);
        }
        assert checkRep();
    }

    /**
     * Adds irrigation water to this zone. One liter raises moisture by one percentage
     * point (a simplification), but moisture never goes above 100.
     *
     * <p>Precondition: liters &gt; 0.
     * <p>Postcondition: getTotalLiters() increased by exactly liters;
     * getMoisture() == min(100, old moisture + liters).
     *
     * @param liters amount of water given to the zone
     * @throws IllegalArgumentException if liters is not positive
     */
    public synchronized void addWater(int liters) {
        assert checkRep();
        if (liters <= 0) {
            throw new IllegalArgumentException("liters must be positive: " + liters);
        }
        moisture = Math.min(100, moisture + liters);
        totalLiters += liters;
        assert checkRep();
    }

    /**
     * Returns the zone name.
     *
     * @return the zone id, never null or empty
     */
    public synchronized String getZoneId() {
        assert checkRep();
        String result = zoneId;
        assert checkRep();
        return result;
    }

    /**
     * Returns the current soil moisture.
     *
     * @return moisture in percent, 0..100
     */
    public synchronized int getMoisture() {
        assert checkRep();
        int result = moisture;
        assert checkRep();
        return result;
    }

    /**
     * Returns the total irrigation water this zone has received.
     *
     * @return liters, 0 or more
     */
    public synchronized int getTotalLiters() {
        assert checkRep();
        int result = totalLiters;
        assert checkRep();
        return result;
    }

    /**
     * Returns the most recent moisture readings.
     *
     * <p>Postcondition: the result is a COPY. Changing it does not change this zone.
     *
     * @return a new list with at most {@value #MAX_HISTORY} readings, oldest first
     */
    public synchronized List<Integer> getHistory() {
        assert checkRep();
        List<Integer> copy = new ArrayList<>(history);         // defensive copy (out)
        assert checkRep();
        return copy;
    }

    /**
     * Returns a short text description.
     *
     * @return text like "zone1[moisture=42%, water=30L]"
     */
    @Override
    public synchronized String toString() {
        assert checkRep();
        String result = zoneId + "[moisture=" + moisture + "%, water=" + totalLiters + "L]";
        assert checkRep();
        return result;
    }

    /** Checks the representation invariant; throws AssertionError with a message if broken. */
    private boolean checkRep() {
        if (zoneId == null || zoneId.isEmpty()) {
            throw new AssertionError("RI broken: zoneId null or empty");
        }
        if (moisture < 0 || moisture > 100) {
            throw new AssertionError("RI broken: moisture out of 0..100: " + moisture);
        }
        if (totalLiters < 0) {
            throw new AssertionError("RI broken: totalLiters negative: " + totalLiters);
        }
        if (history.size() > MAX_HISTORY) {
            throw new AssertionError("RI broken: history longer than " + MAX_HISTORY);
        }
        for (int h : history) {
            if (h < 0 || h > 100) {
                throw new AssertionError("RI broken: history value out of range: " + h);
            }
        }
        return true;
    }
}
