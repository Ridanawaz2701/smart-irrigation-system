package irrigation.model;

import java.io.PrintStream;
import java.util.ArrayList;
import java.util.List;

/**
 * A thread-safe, append-only log that all zone threads write to (shared data repository).
 *
 * <p>Abstraction function: AF(entries) = "the sequence of messages recorded so far,
 * oldest first".
 *
 * <p>Representation invariant: entries is non-null and contains no null.
 *
 * <p>Rep exposure safety: entries is private; {@link #snapshot()} hands out an
 * immutable {@link EventLog} copy.
 *
 * <p>Thread safety: every method is {@code synchronized} on this object, so messages
 * are appended one at a time and are never lost or interleaved.
 */
public final class ActionLog {

    private final List<String> entries = new ArrayList<>();
    private final PrintStream echo;

    /**
     * Creates an empty log that also prints each message to the given stream.
     *
     * @param echo where to print messages as they arrive, or null to print nothing
     */
    public ActionLog(PrintStream echo) {
        this.echo = echo;
    }

    /** Creates an empty log that prints nothing. */
    public ActionLog() {
        this(null);
    }

    /**
     * Appends a message.
     *
     * <p>Precondition: message is non-null.
     * <p>Postcondition: size() increased by 1 and the message is the newest entry.
     *
     * @param message the text to record
     * @throws NullPointerException if message is null
     */
    public synchronized void record(String message) {
        if (message == null) {
            throw new NullPointerException("message must not be null");
        }
        entries.add(message);
        if (echo != null) {
            echo.println(message);
        }
    }

    /**
     * Returns an immutable copy of everything recorded so far.
     *
     * @return snapshot of the messages, oldest first
     */
    public synchronized EventLog snapshot() {
        return new EventLog(entries);
    }

    /**
     * Returns the number of messages recorded so far.
     *
     * @return number of messages, 0 or more
     */
    public synchronized int size() {
        return entries.size();
    }
}
