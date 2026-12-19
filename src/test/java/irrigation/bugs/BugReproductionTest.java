package irrigation.bugs;

import static org.junit.jupiter.api.Assertions.*;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

/**
 * Bug Fix Sprint support: these tests REPRODUCE two classic bugs on purpose, using small
 * "broken" copies of our classes. Each test passes when the bug is successfully reproduced.
 * The real classes (WaterTank, ZoneState) contain the fixes. See docs/BUG_LOG.md.
 */
class BugReproductionTest {

    // ------------------------------------------------------------------
    // BUG 1: race condition (check-then-act without a lock)
    // ------------------------------------------------------------------

    /** BROKEN tank: the check and the update are separate steps with no lock. */
    static final class UnsafeTank {
        int level;

        UnsafeTank(int level) {
            this.level = level;
        }

        boolean tryDraw(int liters) {
            if (level >= liters) {          // CHECK
                pause();                    // another thread may run right here ...
                level -= liters;            // ... then ACT on a stale check
                return true;
            }
            return false;
        }

        private static void pause() {
            try {
                Thread.sleep(50);           // makes the unlucky timing certain, for a repeatable demo
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    @Test
    void bug1_twoThreadsBothTakeTheLastWater() throws InterruptedException {
        UnsafeTank tank = new UnsafeTank(10);        // only enough for ONE draw of 10
        AtomicInteger litersTaken = new AtomicInteger();
        CountDownLatch go = new CountDownLatch(1);
        Runnable draw = () -> {
            try {
                go.await();
            } catch (InterruptedException e) {
                return;
            }
            if (tank.tryDraw(10)) {
                litersTaken.addAndGet(10);
            }
        };
        Thread a = new Thread(draw);
        Thread b = new Thread(draw);
        a.start();
        b.start();
        go.countDown();
        a.join();
        b.join();

        // Both threads passed the check, so 20 L were taken from a 10 L tank:
        assertEquals(20, litersTaken.get(), "bug reproduced: 20 L were taken from a 10 L tank");
        // We do not check tank.level. "level -= liters" is itself not atomic, so it usually ends at
        // -10, but at 0 if one thread overwrites the other's update (see Bug 3 in docs/BUG_LOG.md).
        // The runtime assertion that LOCALIZES the bug is the representation invariant 0 <= level.
        // In the real WaterTank, checkRep() throws exactly here (see docs/BUG_LOG.md).
    }

    // ------------------------------------------------------------------
    // BUG 2: representation invariant violated (moisture above 100)
    // ------------------------------------------------------------------

    /** BROKEN zone: forgot Math.min(100, ...) in addWater, but still has checkRep(). */
    static final class UnclampedZone {
        private int moisture;

        UnclampedZone(int moisture) {
            this.moisture = moisture;
        }

        void addWater(int liters) {
            assert checkRep();
            moisture = moisture + liters;      // BUG: missing Math.min(100, ...)
            assert checkRep();                 // <- the runtime assertion catches it here
        }

        private boolean checkRep() {
            if (moisture < 0 || moisture > 100) {
                throw new AssertionError("RI broken: moisture out of 0..100: " + moisture);
            }
            return true;
        }
    }

    @Test
    void bug2_moistureAbove100IsCaughtByCheckRep() {
        UnclampedZone zone = new UnclampedZone(80);
        // (Maven surefire runs tests with assertions enabled, so the assert fires.)
        AssertionError e = assertThrows(AssertionError.class, () -> zone.addWater(50));
        assertTrue(e.getMessage().contains("130"), "message shows the bad value: " + e.getMessage());
    }
}
