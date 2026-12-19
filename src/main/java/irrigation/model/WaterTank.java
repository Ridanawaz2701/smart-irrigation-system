package irrigation.model;

import java.util.concurrent.locks.ReentrantLock;

/**
 * Abstract data type (ADT): the ONE water tank shared by all zones (shared memory).
 * Several zone threads draw water from it at the same time, so it must be thread-safe.
 *
 * <p>Abstraction function: AF(capacity, level) = "a water tank that can hold capacity
 * liters and currently contains level liters".
 *
 * <p>Representation invariant: capacity &gt; 0 and 0 &lt;= level &lt;= capacity.
 *
 * <p>Rep exposure safety: all fields are private ints (values) or a private lock; no
 * mutable object is ever returned.
 *
 * <p>Thread safety argument (see also docs/THREAD_SAFETY.md): the field {@code level}
 * is only read or written while holding {@code lock}. In {@link #tryDraw(int)} the
 * check ("is there enough water?") and the update ("take the water") happen inside ONE
 * critical section, so no other thread can change {@code level} between them. Therefore
 * two threads can never both take the last liters, and level can never become negative.
 *
 * <p>Every public method calls {@code assert checkRep();} at its start and end.
 */
public final class WaterTank {

    private final int capacity;
    private int level;
    private final ReentrantLock lock = new ReentrantLock();

    /**
     * Creates a full tank.
     *
     * <p>Precondition: capacity &gt; 0.
     * <p>Postcondition: getCapacity() == capacity and getLevel() == capacity.
     *
     * @param capacity size of the tank in liters
     * @throws IllegalArgumentException if capacity is not positive
     */
    public WaterTank(int capacity) {
        if (capacity <= 0) {
            throw new IllegalArgumentException("capacity must be positive: " + capacity);
        }
        this.capacity = capacity;
        this.level = capacity;
        assert checkRep();
    }

    /**
     * Tries to take water out of the tank, all or nothing and atomically.
     *
     * <p>Precondition: liters &gt; 0.
     * <p>Postcondition: if the result is true, the level decreased by exactly liters;
     * if the result is false, the level is unchanged (there was not enough water).
     * In both cases the level is still &gt;= 0.
     *
     * @param liters amount to take
     * @return true if the water was taken, false if the tank holds less than liters
     * @throws IllegalArgumentException if liters is not positive
     */
    public boolean tryDraw(int liters) {
        if (liters <= 0) {
            throw new IllegalArgumentException("liters must be positive: " + liters);
        }
        lock.lock();
        try {
            assert checkRep();
            boolean taken = false;
            if (level >= liters) {      // check ...
                level -= liters;        // ... and act, inside the SAME critical section
                taken = true;
            }
            assert checkRep();
            return taken;
        } finally {
            lock.unlock();
        }
    }

    /**
     * Returns how much water is in the tank now.
     *
     * @return current level in liters, 0..capacity
     */
    public int getLevel() {
        lock.lock();
        try {
            assert checkRep();
            int result = level;
            assert checkRep();
            return result;
        } finally {
            lock.unlock();
        }
    }

    /**
     * Returns the size of the tank.
     *
     * @return capacity in liters, always positive
     */
    public int getCapacity() {
        lock.lock();
        try {
            assert checkRep();
            int result = capacity;
            assert checkRep();
            return result;
        } finally {
            lock.unlock();
        }
    }

    /** Checks the representation invariant; throws AssertionError with a message if broken. */
    private boolean checkRep() {
        if (capacity <= 0) {
            throw new AssertionError("RI broken: capacity not positive: " + capacity);
        }
        if (level < 0 || level > capacity) {
            throw new AssertionError("RI broken: level " + level + " not in 0.." + capacity);
        }
        return true;
    }
}
