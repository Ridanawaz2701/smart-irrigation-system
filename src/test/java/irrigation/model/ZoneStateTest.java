package irrigation.model;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Testing strategy
 *
 * <p>constructor: initialMoisture -1 | 0 | 50 | 100 | 101; zoneId null | empty
 * <p>applyReading: reading of this zone | of another zone | null; history shorter than 5 | exactly 5 | longer
 * <p>addWater: liters -1 | 0 | 1 | amount that stays below 100 | amount that would pass 100 (clamped)
 * <p>rep exposure (whitebox): getHistory() result can be modified without changing the zone
 * <p>checkRep: runs automatically in every public method (assertions are enabled by Maven/surefire)
 */
class ZoneStateTest {

    private static TelemetryRecord reading(String zone, int moisture) {
        return new TelemetryRecord(zone, moisture, 25, 0L);
    }

    @Test
    void newZone() {
        ZoneState z = new ZoneState("zone1", 50);
        assertEquals("zone1", z.getZoneId());
        assertEquals(50, z.getMoisture());
        assertEquals(0, z.getTotalLiters());
        assertTrue(z.getHistory().isEmpty());
    }

    @Test
    void constructorBoundaries() {
        assertDoesNotThrow(() -> new ZoneState("z", 0));
        assertDoesNotThrow(() -> new ZoneState("z", 100));
        assertThrows(IllegalArgumentException.class, () -> new ZoneState("z", -1));
        assertThrows(IllegalArgumentException.class, () -> new ZoneState("z", 101));
        assertThrows(NullPointerException.class, () -> new ZoneState(null, 50));
        assertThrows(IllegalArgumentException.class, () -> new ZoneState("", 50));
    }

    @Test
    void applyReadingUpdatesMoistureAndHistory() {
        ZoneState z = new ZoneState("zone1", 50);
        z.applyReading(reading("zone1", 40));
        z.applyReading(reading("zone1", 30));
        assertEquals(30, z.getMoisture());
        assertEquals(List.of(40, 30), z.getHistory());
    }

    @Test
    void historyKeepsOnlyNewestFive() {
        ZoneState z = new ZoneState("zone1", 50);
        for (int m = 1; m <= 7; m++) {
            z.applyReading(reading("zone1", m));
        }
        assertEquals(List.of(3, 4, 5, 6, 7), z.getHistory());
    }

    @Test
    void applyReadingRejectsWrongZoneAndNull() {
        ZoneState z = new ZoneState("zone1", 50);
        assertThrows(IllegalArgumentException.class, () -> z.applyReading(reading("zone2", 10)));
        assertThrows(NullPointerException.class, () -> z.applyReading(null));
        assertEquals(50, z.getMoisture());     // unchanged after the failures
    }

    @Test
    void addWaterIncreasesMoistureAndTotal() {
        ZoneState z = new ZoneState("zone1", 50);
        z.addWater(10);
        assertEquals(60, z.getMoisture());
        assertEquals(10, z.getTotalLiters());
    }

    @Test
    void addWaterNeverPushesMoistureAbove100() {
        ZoneState z = new ZoneState("zone1", 95);
        z.addWater(20);
        assertEquals(100, z.getMoisture());
        assertEquals(20, z.getTotalLiters());   // all water counts, moisture is just capped
    }

    @Test
    void addWaterRejectsNonPositive() {
        ZoneState z = new ZoneState("zone1", 50);
        assertThrows(IllegalArgumentException.class, () -> z.addWater(0));
        assertThrows(IllegalArgumentException.class, () -> z.addWater(-5));
        assertEquals(0, z.getTotalLiters());
    }

    @Test
    void noRepExposureThroughGetHistory() {
        ZoneState z = new ZoneState("zone1", 50);
        z.applyReading(reading("zone1", 40));
        List<Integer> leaked = z.getHistory();
        leaked.add(999);          // try to corrupt the zone from outside
        leaked.clear();
        assertEquals(List.of(40), z.getHistory());
    }
}
