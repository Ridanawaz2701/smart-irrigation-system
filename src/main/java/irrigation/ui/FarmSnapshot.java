package irrigation.ui;

import java.util.List;

/**
 * What the farm looks like at one moment (an immutable data transfer object).
 *
 * @param status       whether the zone threads are still working
 * @param tankLevel    water in the tank now, in liters
 * @param tankCapacity size of the tank, in liters
 * @param zones        the zones, in order
 * @param events       everything that happened so far, oldest first
 */
public record FarmSnapshot(Status status, int tankLevel, int tankCapacity, List<ZoneView> zones,
                           List<FarmEvent> events) {

    /** The life cycle of a run. */
    public enum Status {
        /** created but not started */
        READY,
        /** at least one zone thread is working */
        RUNNING,
        /** every zone thread handled all its readings */
        FINISHED,
        /** the user stopped the run early, and every zone thread has ended */
        STOPPED
    }

    /**
     * One zone at one moment.
     *
     * @param id          name of the zone
     * @param moisture    soil moisture now, in percent
     * @param totalLiters irrigation water received so far
     * @param history     last readings, oldest first
     */
    public record ZoneView(String id, int moisture, int totalLiters, List<Integer> history) {
        /**
         * Creates a view. Postcondition: later changes to the given list do not affect it.
         *
         * @throws NullPointerException if the list is null
         */
        public ZoneView {
            history = List.copyOf(history);
        }
    }

    /**
     * Creates a snapshot. Postcondition: later changes to the given lists do not affect it
     * (defensive copies).
     *
     * @throws NullPointerException if a list is null
     */
    public FarmSnapshot {
        zones = List.copyOf(zones);
        events = List.copyOf(events);
    }

    /**
     * Returns the water that left the tank.
     *
     * @return liters, 0 or more
     */
    public int litersDrawn() {
        return tankCapacity - tankLevel;
    }

    /**
     * Returns the water that reached the zones. When the run is over this equals
     * {@link #litersDrawn()}; while it is running, the two can differ for a moment by the
     * water that is on its way.
     *
     * @return liters, 0 or more
     */
    public int litersDelivered() {
        return zones.stream().mapToInt(ZoneView::totalLiters).sum();
    }
}
