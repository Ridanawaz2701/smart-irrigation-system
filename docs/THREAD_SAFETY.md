# Thread safety and race-condition argument

## 1. What is shared between threads?

| Data | Who touches it | How it is made safe |
|---|---|---|
| `WaterTank.level` | all zone threads (and main at the end) | Only accessed while holding a `ReentrantLock`. Check and update are inside ONE critical section. |
| `ActionLog.entries` | all zone threads | Every method is `synchronized`. |
| `ZoneState` fields | its own worker thread; main reads it after `join()` | Every public method is `synchronized` (and the object is effectively confined to one worker). |
| `List<Ast.Rule>` rules | all engines read it | Immutable (`List.copyOf`, records). Immutable data can be shared freely. |
| `TelemetryRecord` | created and used by one worker | Immutable record. |
| `SensorSimulator`, `PolicyEngine`, `ZoneAgentWorker` | exactly one thread each | **Thread confinement**: they are never shared, so they need no locks. |
| `FarmSession.events` (dashboard) | zone threads add, web threads read | Only used while holding the session's lock; readers get an immutable copy (`FarmSnapshot`). |

This is the **shared-memory** concurrency model: threads communicate by reading and writing shared
objects (the tank and the log), and locks protect those objects.

## 2. The race condition we prevent

Without a lock, `tryDraw` is *check-then-act*:

```java
if (level >= liters) {   // CHECK
    level -= liters;     // ACT
}
```

Tank level = 10, zone A and zone B both want 10 liters:

| Step | Thread A | Thread B | level |
|---|---|---|---|
| 1 | checks `10 >= 10` -> true | | 10 |
| 2 | | checks `10 >= 10` -> true | 10 |
| 3 | `level -= 10` | | 0 |
| 4 | | `level -= 10` | **-10** |

20 liters left a 10-liter tank. This is demonstrated, repeatably, by `BugReproductionTest.bug1_...`.

## 3. Proof that the real `WaterTank` is safe

Claim: *the representation invariant `0 <= level <= capacity` holds whenever no thread is inside a tank method,
and no liters are created or destroyed.*

1. `level` is only read or written while holding `lock` (all four places: `tryDraw`, `getLevel`, `getCapacity`
   and the constructor, where no other thread can have the object yet).
2. A `ReentrantLock` allows only one thread inside the critical section at a time (mutual exclusion). So the
   critical sections are executed one after another, in some order (serialization).
3. Take any single critical section of `tryDraw(n)`. At its start the invariant holds (induction hypothesis).
   - If `level >= n`: `level` becomes `level - n >= 0` and stays `<= capacity`.
   - Otherwise `level` is unchanged.
   So the invariant holds at its end.
4. The first state (constructor) satisfies the invariant (`level == capacity > 0`). By induction over the
   serialized critical sections, the invariant always holds. Therefore `level` can never become negative.
5. Check and update are in the same critical section, so the interleaving in section 2 is impossible: between
   step 1 and step 3 no other thread can run `tryDraw`.

`unlock()` is in a `finally` block, so the lock is released even if an exception (for example a failed
`checkRep()`) is thrown.

## 4. Visibility

`Thread.start()` and `Thread.join()` create happens-before edges, so when `Main` reads the final values after
`join()`, it sees everything the workers wrote. The lock/unlock pairs give the same guarantee between workers.

## 5. Deadlock

A deadlock needs a thread that holds one lock while waiting for another. In this program no thread ever does:
`PolicyEngine.execute` calls `tank.tryDraw(..)` (takes and releases the tank lock), and only afterwards
`zone.addWater(..)` (takes and releases the zone lock), and only afterwards `log.record(..)`. The locks are
never nested, so a circular wait cannot happen.

The dashboard keeps this property. The engine holds no lock when it calls its `EngineListener`, and
`FarmSession.snapshot()` releases the session lock before it asks the zones and the tank for their values.
`DashboardServer` does take the session lock while holding its own, but nothing ever does the reverse.

## 6. One honest limitation

Between `tank.tryDraw` and `zone.addWater` another thread may look at the tank. So *while the program runs*, the
tank level and the sum of the zone totals can differ by the amount currently "in transit". After all threads have
been joined they are exactly equal. `Main` and `PolicyEngineIntegrationTest.manyZonesInParallelConserveWater`
check this equality.

## 7. How it is tested

* `WaterTankTest.manyThreadsNeverOverdrawTheTank`: 8 threads make 400,000 attempts to draw 1 L from a 200,000 L tank.
  Exactly 200,000 must succeed, liters taken must equal successful draws, and the level must end at 0.
  (This kind of test is *probabilistic*: a race may need a multi-core CPU and some luck to show up, so a passing run
  is evidence, not proof. The proof is the argument in section 3.)
* `PolicyEngineIntegrationTest.manyZonesInParallelConserveWater`: 6 zone workers run in parallel, repeated 20 times;
  water must be conserved every time.
* `FarmSessionTest.waterIsConservedWhenTheTankRunsEmpty`: the same equality for dashboard runs, repeated 30 times.
* `BugReproductionTest.bug1_...`: shows what happens WITHOUT the lock. It is *deterministic* because the broken
  copy sleeps between check and update, which forces the unlucky interleaving.
