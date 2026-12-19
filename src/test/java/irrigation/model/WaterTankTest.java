package irrigation.model;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

/**
 * Testing strategy
 *
 * <p>constructor: capacity -1 | 0 | 1 | large
 * <p>tryDraw: liters -1 | 0 | less than level | exactly level (boundary) | more than level
 * <p>concurrency: many threads draw 1 L each from a tank. Whatever the interleaving,
 * the number of successful draws must equal the capacity and the level must end at 0.
 */
class WaterTankTest {

    @Test
    void newTankIsFull() {
        WaterTank t = new WaterTank(100);
        assertEquals(100, t.getCapacity());
        assertEquals(100, t.getLevel());
    }

    @Test
    void constructorRejectsNonPositiveCapacity() {
        assertThrows(IllegalArgumentException.class, () -> new WaterTank(0));
        assertThrows(IllegalArgumentException.class, () -> new WaterTank(-1));
        assertDoesNotThrow(() -> new WaterTank(1));
    }

    @Test
    void drawLessThanLevel() {
        WaterTank t = new WaterTank(100);
        assertTrue(t.tryDraw(30));
        assertEquals(70, t.getLevel());
    }

    @Test
    void drawExactlyTheLevelEmptiesTheTank() {
        WaterTank t = new WaterTank(50);
        assertTrue(t.tryDraw(50));
        assertEquals(0, t.getLevel());
    }

    @Test
    void drawMoreThanLevelFailsAndChangesNothing() {
        WaterTank t = new WaterTank(50);
        assertFalse(t.tryDraw(51));
        assertEquals(50, t.getLevel());
        assertTrue(t.tryDraw(40));
        assertFalse(t.tryDraw(11));
        assertEquals(10, t.getLevel());
    }

    @Test
    void drawRejectsNonPositive() {
        WaterTank t = new WaterTank(50);
        assertThrows(IllegalArgumentException.class, () -> t.tryDraw(0));
        assertThrows(IllegalArgumentException.class, () -> t.tryDraw(-3));
    }

    @Test
    void manyThreadsNeverOverdrawTheTank() throws InterruptedException {
        final int capacity = 200_000;
        final int threadCount = 8;
        final int attemptsPerThread = 50_000;    // 8 * 50,000 = 400,000 attempts for 200,000 liters
        WaterTank tank = new WaterTank(capacity);
        AtomicInteger successes = new AtomicInteger();
        CountDownLatch startSignal = new CountDownLatch(1);

        List<Thread> threads = new ArrayList<>();
        for (int i = 0; i < threadCount; i++) {
            Thread t = new Thread(() -> {
                try {
                    startSignal.await();
                } catch (InterruptedException e) {
                    return;
                }
                for (int k = 0; k < attemptsPerThread; k++) {
                    if (tank.tryDraw(1)) {
                        successes.incrementAndGet();
                    }
                }
            });
            threads.add(t);
            t.start();
        }
        startSignal.countDown();                 // release all threads at the same moment
        for (Thread t : threads) {
            t.join();
        }

        // Water conservation: every successful draw removed exactly 1 liter, no more, no less.
        assertEquals(capacity - tank.getLevel(), successes.get(), "liters taken must equal successful draws");
        // There were more attempts than liters, so the tank must end exactly empty.
        assertEquals(capacity, successes.get(), "exactly the capacity must have been drawn");
        assertEquals(0, tank.getLevel());
    }
}
