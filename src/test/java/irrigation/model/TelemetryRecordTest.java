package irrigation.model;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import org.junit.jupiter.api.Test;

/**
 * Testing strategy (equivalence partitions + boundary values)
 *
 * <p>moisture: below range (-1) | lowest valid (0) | middle (50) | highest valid (100) | above range (101)
 * <p>temperature: below range (-31) | lowest valid (-30) | middle (25) | highest valid (70) | above range (71)
 * <p>zoneId: null | empty | normal
 * <p>immutability: every field is final.
 */
class TelemetryRecordTest {

    @Test
    void validMiddleValues() {
        TelemetryRecord r = new TelemetryRecord("zone1", 50, 25, 123L);
        assertEquals("zone1", r.zoneId());
        assertEquals(50, r.moisture());
        assertEquals(25, r.temperature());
        assertEquals(123L, r.timestampMillis());
    }

    @Test
    void moistureBoundaries() {
        assertDoesNotThrow(() -> new TelemetryRecord("z", 0, 25, 0));
        assertDoesNotThrow(() -> new TelemetryRecord("z", 100, 25, 0));
        assertThrows(IllegalArgumentException.class, () -> new TelemetryRecord("z", -1, 25, 0));
        assertThrows(IllegalArgumentException.class, () -> new TelemetryRecord("z", 101, 25, 0));
    }

    @Test
    void temperatureBoundaries() {
        assertDoesNotThrow(() -> new TelemetryRecord("z", 50, -30, 0));
        assertDoesNotThrow(() -> new TelemetryRecord("z", 50, 70, 0));
        assertThrows(IllegalArgumentException.class, () -> new TelemetryRecord("z", 50, -31, 0));
        assertThrows(IllegalArgumentException.class, () -> new TelemetryRecord("z", 50, 71, 0));
    }

    @Test
    void badZoneId() {
        assertThrows(NullPointerException.class, () -> new TelemetryRecord(null, 50, 25, 0));
        assertThrows(IllegalArgumentException.class, () -> new TelemetryRecord("", 50, 25, 0));
    }

    @Test
    void allFieldsAreFinal() {
        for (Field f : TelemetryRecord.class.getDeclaredFields()) {
            if (!Modifier.isStatic(f.getModifiers())) {
                assertTrue(Modifier.isFinal(f.getModifiers()), "field not final: " + f.getName());
                assertTrue(Modifier.isPrivate(f.getModifiers()), "field not private: " + f.getName());
            }
        }
    }
}
