package irrigation.model;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Testing strategy (whitebox: rep exposure audit)
 *
 * <p>input list: empty | one element | many elements | contains null | null list
 * <p>defensive copy IN: change the original list after construction -> log unchanged
 * <p>defensive copy OUT: change the returned list -> log unchanged
 */
class EventLogTest {

    @Test
    void emptyLog() {
        EventLog log = new EventLog(new ArrayList<>());
        assertEquals(0, log.size());
        assertTrue(log.getEntries().isEmpty());
    }

    @Test
    void keepsOrder() {
        EventLog log = new EventLog(Arrays.asList("a", "b", "c"));
        assertEquals(Arrays.asList("a", "b", "c"), log.getEntries());
        assertEquals(3, log.size());
    }

    @Test
    void changingInputListAfterwardsDoesNotChangeLog() {
        List<String> input = new ArrayList<>(List.of("a", "b"));
        EventLog log = new EventLog(input);
        input.add("HACK");
        input.set(0, "HACK");
        assertEquals(List.of("a", "b"), log.getEntries());
    }

    @Test
    void changingReturnedListDoesNotChangeLog() {
        EventLog log = new EventLog(List.of("a", "b"));
        List<String> out = log.getEntries();
        out.add("HACK");
        out.clear();
        assertEquals(List.of("a", "b"), log.getEntries());
        assertEquals(2, log.size());
    }

    @Test
    void rejectsNulls() {
        assertThrows(NullPointerException.class, () -> new EventLog(null));
        assertThrows(NullPointerException.class, () -> new EventLog(Arrays.asList("a", null)));
    }
}
