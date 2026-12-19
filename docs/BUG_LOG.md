# Bug fix sprint log

Requirement: reproduce, localize and resolve at least two non-trivial bugs using runtime assertions.

> **Be honest in your submission.** Bugs 1 and 2 below are classic bugs that were turned into
> repeatable demonstrations (`src/test/java/irrigation/bugs/BugReproductionTest.java`) so you can reproduce
> them yourself and write them up in your own words. While you develop, you will also hit real bugs of your own
> (a `<` that should be `<=`, a forgotten `Math.min`, a null). **Add them as Bug 3, 4, ... with the same
> template.** Your own bugs are the best material for the viva.

Run the reproductions:

```bash
mvn -Dtest=BugReproductionTest test
```

---

## Bug 1: the tank goes negative (race condition)

**Symptom.** Two zones irrigate at the same time and the tank ends with a negative level, or the summary says
"WATER ACCOUNTING ERROR".

**Reproduce.** `BugReproductionTest.bug1_twoThreadsBothTakeTheLastWater`: a tank with 10 L, two threads each draw 10 L
at the same moment. The test shows that both draws succeed, so 20 L leave a 10 L tank.

**Localize.**
1. The runtime assertion that catches it is the representation invariant of the tank: `0 <= level`. If the
   broken `tryDraw` is placed in the real `WaterTank`, `assert checkRep();` at the end of the method throws
   `AssertionError: RI broken: level -10 not in 0..10`, which points to the method and the exact value.
2. Reading `tryDraw`: the check `level >= liters` and the update `level -= liters` are two separate steps.
3. Thread diagram: both threads pass the check before either updates (see `docs/THREAD_SAFETY.md`, section 2).

**Root cause.** Check-then-act without mutual exclusion; the check is stale when the action runs.

**Fix.** `WaterTank.tryDraw` takes a `ReentrantLock` and does check and update inside one critical section;
`unlock()` is in `finally`.

**Prevent.** `WaterTankTest.manyThreadsNeverOverdrawTheTank` (8 threads, 400,000 attempts) and
`PolicyEngineIntegrationTest.manyZonesInParallelConserveWater` (water conservation).

---

## Bug 2: moisture above 100% (representation invariant violated)

**Symptom.** After irrigating a zone that was already wet, its moisture shows 130%.

**Reproduce.** `BugReproductionTest.bug2_moistureAbove100IsCaughtByCheckRep`: a zone at 80% receives 50 L.

**Localize.** With assertions enabled, `assert checkRep();` at the END of `addWater` throws
`AssertionError: RI broken: moisture out of 0..100: 130`. Because `checkRep()` is called at the start and the end
of every public method, the failing assertion at the end of `addWater` (but not at its start) proves that
`addWater` itself broke the invariant, not some earlier call.

**Root cause.** `moisture = moisture + liters;` forgot to cap the value at 100.

**Fix.** `moisture = Math.min(100, moisture + liters);` in `ZoneState.addWater`.

**Prevent.** `ZoneStateTest.addWaterNeverPushesMoistureAbove100` (boundary partition: an amount that would pass 100).

---

## Bug 3: the test for Bug 1 fails at random

**Symptom.** `mvn test` is green most of the time, but sometimes `bug1_twoThreadsBothTakeTheLastWater` fails with
`expected: <-10> but was: <0>`, although no code was changed.

**Reproduce.** Run only this test many times in a loop. It failed in 42 of 1500 runs.

**Localize.**
1. The assertion shows the exact value: the level is 0, not -10. So only one of the two subtractions was kept.
2. Both threads passed the check, so both executed `level -= liters`.
3. That statement is three steps: read `level`, subtract, write it back. If both threads read 10 before either one
   writes, both write 0. This is a **lost update**.

**Root cause.** The test expected one exact result from code that has a race condition on purpose. The pause before the
update makes both threads pass the check, but it does not fix the order of the two updates.

**Fix.** `BugReproductionTest`: count the liters that were handed out with an `AtomicInteger` and expect 20. That is the
real damage (20 L from a 10 L tank), and it does not depend on the order of the updates. The real `WaterTank` was never
affected, because its lock covers the whole update.

**Prevent.** The same loop of 1500 runs passes without a failure.

---

## Template for your own bugs

```
## Bug N: <short title>
Symptom:        what you saw (output / exception)
Reproduce:      exact steps, input or failing test
Localize:       which assertion / print / debugger step pointed to the cause, and how you narrowed it down
Root cause:     one sentence
Fix:            what you changed (file + method), and the commit hash
Prevent:        the test you added so it never comes back
```
