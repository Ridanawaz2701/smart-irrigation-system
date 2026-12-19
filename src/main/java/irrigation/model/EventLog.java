package irrigation.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * An immutable snapshot of log messages (a data transfer object).
 *
 * <p>This class holds a mutable type (a List), so it uses <b>defensive copying</b>
 * in the constructor and in the getter. That is what keeps it immutable.
 *
 * <p>Abstraction function: AF(entries) = "the ordered list of messages entries[0..n-1],
 * oldest first".
 *
 * <p>Representation invariant: entries is non-null and has no null element.
 *
 * <p>Rep exposure safety: the constructor stores a COPY of the caller's list and
 * {@link #getEntries()} returns a COPY of the internal list, so no caller ever
 * holds a reference to our internal list. Strings are immutable.
 */
public final class EventLog {

    private final List<String> entries;

    /**
     * Creates a snapshot of the given messages.
     *
     * <p>Precondition: entries and all its elements are non-null.
     * <p>Postcondition: this log contains the same messages in the same order, and
     * later changes to the given list do NOT affect this log.
     *
     * @param entries the messages, oldest first
     * @throws NullPointerException if entries or any element is null
     */
    public EventLog(List<String> entries) {
        Objects.requireNonNull(entries, "entries must not be null");
        List<String> copy = new ArrayList<>(entries);          // defensive copy (in)
        for (String e : copy) {
            Objects.requireNonNull(e, "entry must not be null");
        }
        this.entries = copy;
        assert checkRep();
    }

    /**
     * Returns the messages.
     *
     * <p>Precondition: none.
     * <p>Postcondition: the result has the same messages as this log; changing the
     * result does not change this log.
     *
     * @return a new list with all messages, oldest first
     */
    public List<String> getEntries() {
        assert checkRep();
        List<String> result = new ArrayList<>(entries);        // defensive copy (out)
        assert checkRep();
        return result;
    }

    /**
     * Returns the number of messages.
     *
     * @return number of messages, 0 or more
     */
    public int size() {
        assert checkRep();
        int n = entries.size();
        assert checkRep();
        return n;
    }

    /** Checks the representation invariant; throws AssertionError with a message if broken. */
    private boolean checkRep() {
        if (entries == null) {
            throw new AssertionError("RI broken: entries is null");
        }
        for (String e : entries) {
            if (e == null) {
                throw new AssertionError("RI broken: null entry");
            }
        }
        return true;
    }
}
