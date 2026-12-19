package irrigation.engine;

import static org.junit.jupiter.api.Assertions.*;

import irrigation.dsl.ParseResult;
import irrigation.dsl.PolicyLoader;
import irrigation.model.ActionLog;
import irrigation.model.TelemetryRecord;
import irrigation.model.WaterTank;
import irrigation.model.ZoneState;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Testing strategy (integration: parser + engine + ADTs + threads)
 *
 * <p>single reading: no rule fires | IRRIGATE fires with enough water | IRRIGATE fires but tank too low | ALERT fires
 * <p>many zones in parallel: whatever the thread interleaving, water is conserved
 * (water that left the tank == water that reached the zones) and the tank never goes negative.
 */
class PolicyEngineIntegrationTest {

    private static final String POLICY =
            "IF moisture < 30 THEN IRRIGATE 20;\n"
          + "IF temperature > 40 AND moisture < 50 THEN IRRIGATE 10;\n"
          + "IF temperature >= 46 OR moisture == 0 THEN ALERT \"extreme\";\n";

    private static PolicyEngine engineFor(ZoneState zone, WaterTank tank, ActionLog log) {
        ParseResult parsed = PolicyLoader.parse(POLICY);
        assertTrue(parsed.isClean());
        return new PolicyEngine(parsed.rules(), zone, tank, log);
    }

    @Test
    void noRuleFires() {
        ZoneState zone = new ZoneState("z1", 80);
        WaterTank tank = new WaterTank(100);
        ActionLog log = new ActionLog();
        engineFor(zone, tank, log).process(new TelemetryRecord("z1", 80, 25, 0));
        assertEquals(0, log.size());
        assertEquals(100, tank.getLevel());
    }

    @Test
    void irrigateFiresAndTakesWaterFromTank() {
        ZoneState zone = new ZoneState("z1", 80);
        WaterTank tank = new WaterTank(100);
        ActionLog log = new ActionLog();
        engineFor(zone, tank, log).process(new TelemetryRecord("z1", 25, 25, 0));
        assertEquals(80, tank.getLevel());
        assertEquals(20, zone.getTotalLiters());
        assertEquals(45, zone.getMoisture());           // 25 from the reading + 20 liters
        assertEquals(1, log.size());
    }

    @Test
    void irrigateIsSkippedWhenTankTooLow() {
        ZoneState zone = new ZoneState("z1", 80);
        WaterTank tank = new WaterTank(10);             // rule wants 20
        ActionLog log = new ActionLog();
        engineFor(zone, tank, log).process(new TelemetryRecord("z1", 25, 25, 0));
        assertEquals(10, tank.getLevel());
        assertEquals(0, zone.getTotalLiters());
        assertTrue(log.snapshot().getEntries().get(0).contains("SKIPPED"));
    }

    @Test
    void alertFires() {
        ZoneState zone = new ZoneState("z1", 80);
        ActionLog log = new ActionLog();
        engineFor(zone, new WaterTank(100), log).process(new TelemetryRecord("z1", 80, 47, 0));
        assertEquals(1, log.size());
        assertTrue(log.snapshot().getEntries().get(0).contains("ALERT: extreme"));
    }

    @Test
    void severalRulesCanFireForOneReading() {
        ZoneState zone = new ZoneState("z1", 80);
        WaterTank tank = new WaterTank(100);
        ActionLog log = new ActionLog();
        // moisture 25, temp 47 -> rule1 (20 L), rule2 (10 L), rule3 (alert)
        engineFor(zone, tank, log).process(new TelemetryRecord("z1", 25, 47, 0));
        assertEquals(3, log.size());
        assertEquals(70, tank.getLevel());
    }

    @Test
    void readingForAnotherZoneIsRejected() {
        ZoneState zone = new ZoneState("z1", 80);
        PolicyEngine engine = engineFor(zone, new WaterTank(100), new ActionLog());
        assertThrows(IllegalArgumentException.class, () -> engine.process(new TelemetryRecord("z2", 10, 10, 0)));
    }

    @Test
    void manyZonesInParallelConserveWater() throws InterruptedException {
        for (int round = 0; round < 20; round++) {         // repeat to give races a chance to show up
            WaterTank tank = new WaterTank(300);
            ActionLog log = new ActionLog();
            ParseResult parsed = PolicyLoader.parse(POLICY);
            List<ZoneState> zones = new ArrayList<>();
            List<Thread> threads = new ArrayList<>();
            for (int i = 0; i < 6; i++) {
                String id = "zone" + i;
                ZoneState zone = new ZoneState(id, 60);
                zones.add(zone);
                PolicyEngine engine = new PolicyEngine(parsed.rules(), zone, tank, log);
                ZoneAgentWorker worker = new ZoneAgentWorker(zone, new SensorSimulator(id, 7L * i + round), engine, 30, 0);
                threads.add(new Thread(worker));
            }
            threads.forEach(Thread::start);
            for (Thread t : threads) {
                t.join();
            }
            int zoneTotal = zones.stream().mapToInt(ZoneState::getTotalLiters).sum();
            assertTrue(tank.getLevel() >= 0);
            assertEquals(300 - tank.getLevel(), zoneTotal, "water must be conserved in round " + round);
            assertTrue(log.size() > 0);
        }
    }

    @Test
    void workerProcessesExactlyTheRequestedNumberOfReadings() {
        ZoneState zone = new ZoneState("z1", 100);
        ActionLog log = new ActionLog();
        PolicyEngine engine = new PolicyEngine(PolicyLoader.parse("IF moisture >= 0 THEN ALERT \"tick\";").rules(),
                zone, new WaterTank(10), log);
        new ZoneAgentWorker(zone, new SensorSimulator("z1", 1), engine, 5, 0).run();   // run in this thread
        assertEquals(5, log.size());
    }
}
