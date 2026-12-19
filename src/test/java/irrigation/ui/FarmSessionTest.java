package irrigation.ui;

import static org.junit.jupiter.api.Assertions.*;

import irrigation.dsl.Ast;
import irrigation.dsl.PolicyLoader;
import irrigation.engine.EngineListener;
import irrigation.model.ActionLog;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/**
 * Testing strategy
 *
 * <p>rules: none | some; status: ready | running | finished | stopped
 * <p>tank: enough for the whole run | runs empty
 * <p>settings: each value just inside and just outside its range
 * <p>concurrency: water is conserved and events of one zone keep their order, whatever the interleaving
 */
@Timeout(20)
class FarmSessionTest {

    private static final List<Ast.Rule> RULES = PolicyLoader.parse(
            "IF moisture < 60 THEN IRRIGATE 10;\nIF temperature > 30 THEN ALERT \"warm\";").rules();

    private static FarmSession session(int tank, int readings, long delay) {
        return new FarmSession(RULES, new FarmSettings(tank, readings, delay, 1000), new ActionLog());
    }

    @Test
    void newSessionIsReadyWithFullTank() {
        FarmSnapshot s = session(100, 3, 0).snapshot();
        assertEquals(FarmSnapshot.Status.READY, s.status());
        assertEquals(100, s.tankLevel());
        assertEquals(3, s.zones().size());
        assertTrue(s.events().isEmpty());
    }

    @Test
    void noRulesIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> new FarmSession(List.of(), new FarmSettings(100, 1, 0, 1), new ActionLog()));
    }

    @Test
    void finishedRunHandledEveryReading() throws InterruptedException {
        FarmSession session = session(1000, 8, 0);
        session.start();
        session.awaitEnd();
        FarmSnapshot s = session.snapshot();
        assertEquals(FarmSnapshot.Status.FINISHED, s.status());
        assertEquals(3 * 8, s.events().stream().filter(e -> !e.isRule()).count());
        assertTrue(s.events().stream().noneMatch(e -> e.outcome() == EngineListener.Outcome.SKIPPED));
    }

    @Test
    void waterIsConservedWhenTheTankRunsEmpty() throws InterruptedException {
        for (int i = 0; i < 30; i++) {
            FarmSession session = session(50, 20, 0);
            session.start();
            session.awaitEnd();
            FarmSnapshot s = session.snapshot();
            assertEquals(s.litersDrawn(), s.litersDelivered());
            int fromEvents = s.events().stream()
                    .filter(e -> e.outcome() == EngineListener.Outcome.IRRIGATED)
                    .mapToInt(e -> ((Ast.Irrigate) e.rule().action()).liters()).sum();
            assertEquals(s.litersDrawn(), fromEvents);
            assertTrue(s.events().stream().anyMatch(e -> e.outcome() == EngineListener.Outcome.SKIPPED));
        }
    }

    @Test
    void everyRuleEventFollowsItsOwnReading() throws InterruptedException {
        FarmSession session = session(1000, 20, 0);
        session.start();
        session.awaitEnd();
        for (String zone : List.of("zone1", "zone2", "zone3")) {
            FarmEvent lastReading = null;
            for (FarmEvent e : session.snapshot().events()) {
                if (!e.reading().zoneId().equals(zone)) {
                    continue;
                }
                assertEquals("worker-" + zone, e.threadName());
                if (e.isRule()) {
                    assertNotNull(lastReading);
                    assertSame(lastReading.reading(), e.reading());
                } else {
                    lastReading = e;
                }
            }
        }
    }

    @Test
    void stopEndsTheRunEarly() throws InterruptedException {
        FarmSession session = session(100, 50, 5000);
        session.start();
        assertEquals(FarmSnapshot.Status.RUNNING, session.snapshot().status());
        session.stop();
        session.awaitEnd();
        FarmSnapshot s = session.snapshot();
        assertEquals(FarmSnapshot.Status.STOPPED, s.status());
        assertEquals(s.litersDrawn(), s.litersDelivered());
    }

    @Test
    void stopAfterTheEndChangesNothing() throws InterruptedException {
        FarmSession session = session(100, 1, 0);
        session.start();
        session.awaitEnd();
        session.stop();
        assertEquals(FarmSnapshot.Status.FINISHED, session.snapshot().status());
    }

    @Test
    void startingTwiceIsRejected() {
        FarmSession session = session(100, 1, 0);
        session.start();
        assertThrows(IllegalStateException.class, session::start);
    }

    @Test
    void snapshotDoesNotExposeTheRep() {
        FarmSnapshot s = session(100, 1, 0).snapshot();
        assertThrows(UnsupportedOperationException.class, () -> s.events().clear());
        assertThrows(UnsupportedOperationException.class, () -> s.zones().clear());
        List<Integer> history = new ArrayList<>(List.of(1));
        FarmSnapshot.ZoneView view = new FarmSnapshot.ZoneView("z", 1, 0, history);
        history.add(2);
        assertEquals(List.of(1), view.history());
    }

    @Test
    void settingsBoundaries() {
        assertDoesNotThrow(() -> new FarmSettings(10, 1, 0, 0));
        assertDoesNotThrow(() -> new FarmSettings(1000, 50, 5000, 0));
        assertThrows(IllegalArgumentException.class, () -> new FarmSettings(9, 1, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> new FarmSettings(1001, 1, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> new FarmSettings(100, 0, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> new FarmSettings(100, 51, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> new FarmSettings(100, 1, -1, 0));
        assertThrows(IllegalArgumentException.class, () -> new FarmSettings(100, 1, 5001, 0));
    }
}
