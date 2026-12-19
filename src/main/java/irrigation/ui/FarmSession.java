package irrigation.ui;

import irrigation.dsl.Ast;
import irrigation.engine.EngineListener;
import irrigation.engine.PolicyEngine;
import irrigation.engine.SensorSimulator;
import irrigation.engine.ZoneAgentWorker;
import irrigation.model.ActionLog;
import irrigation.model.TelemetryRecord;
import irrigation.model.WaterTank;
import irrigation.model.ZoneState;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Abstract data type (ADT): ONE run of the farm, from pressing Start to the last reading.
 * It puts together the same parts as the console program (one {@link ZoneAgentWorker} thread
 * per zone, one shared {@link WaterTank}), but does not block, so a user interface can look
 * at it while it runs.
 *
 * <p>Abstraction function: AF(zones, tank, events, threads, started, stopRequested) =
 * "a farm run over zones that share tank, in which events happened so far, in that order;
 * it is ready, running, finished or stopped as described by {@link #snapshot()}".
 *
 * <p>Representation invariant: there is one thread per zone and at least one zone; events has
 * no null element; if stopRequested or events is non-empty, then started is true.
 *
 * <p>Rep exposure safety: every field is private and the mutable ones are never returned;
 * {@link #snapshot()} builds an immutable copy.
 *
 * <p>Thread safety: {@code events}, {@code started} and {@code stopRequested} are only used
 * while holding this object's lock; the tank and the zones are thread-safe themselves. This
 * object never asks for a tank or zone lock while it holds its own, so locks are not nested
 * and there can be no deadlock.
 */
public final class FarmSession {

    private static final int[] START_MOISTURE = {60, 45, 70};       // same farm as Main

    private final List<ZoneState> zones = new ArrayList<>();
    private final List<Thread> threads = new ArrayList<>();
    private final WaterTank tank;
    private final List<FarmEvent> events = new ArrayList<>();
    private boolean started;
    private boolean stopRequested;

    /**
     * Creates a run that has not started yet.
     *
     * <p>Precondition: rules is non-empty.
     * <p>Postcondition: snapshot().status() == READY and the tank is full.
     *
     * @param rules    the policy rules
     * @param settings tank size, number of readings, speed and weather
     * @param log      also receives the engine's text messages
     * @throws NullPointerException     if an argument is null
     * @throws IllegalArgumentException if there are no rules
     */
    public FarmSession(List<Ast.Rule> rules, FarmSettings settings, ActionLog log) {
        Objects.requireNonNull(settings, "settings");
        Objects.requireNonNull(log, "log");
        if (rules.isEmpty()) {
            throw new IllegalArgumentException("There is no valid rule to run.");
        }
        tank = new WaterTank(settings.tankLiters());
        EngineListener recorder = new Recorder();
        for (int i = 0; i < START_MOISTURE.length; i++) {
            String id = "zone" + (i + 1);
            ZoneState zone = new ZoneState(id, START_MOISTURE[i]);
            PolicyEngine engine = new PolicyEngine(rules, zone, tank, log, recorder);
            SensorSimulator sensor = new SensorSimulator(id, settings.seed() + i);
            Thread thread = new Thread(new ZoneAgentWorker(zone, sensor, engine,
                    settings.readingsPerZone(), settings.delayMillis()), "worker-" + id);
            thread.setDaemon(true);             // an unfinished run must not keep the program alive
            zones.add(zone);
            threads.add(thread);
        }
        synchronized (this) {
            assert checkRep();
        }
    }

    /**
     * Starts one thread per zone and returns at once.
     *
     * @throws IllegalStateException if this run was already started
     */
    public synchronized void start() {
        assert checkRep();
        if (started) {
            throw new IllegalStateException("This run was already started.");
        }
        started = true;
        threads.forEach(Thread::start);
        assert checkRep();
    }

    /**
     * Asks the zone threads to end early. Does nothing if the run is not running.
     *
     * <p>Postcondition: the threads end after the reading they are working on, so an
     * irrigation is never cut in half.
     */
    public synchronized void stop() {
        assert checkRep();
        if (started && anyThreadAlive()) {
            stopRequested = true;
            threads.forEach(Thread::interrupt);
        }
        assert checkRep();
    }

    /**
     * Waits until every zone thread has ended.
     *
     * <p>Precondition: the run was started.
     *
     * @throws InterruptedException if the calling thread is interrupted while waiting
     */
    public void awaitEnd() throws InterruptedException {
        for (Thread t : threads) {      // the list never changes after construction
            t.join();
        }
    }

    /**
     * Returns what the farm looks like now.
     *
     * <p>Postcondition: if the status is FINISHED or STOPPED, the snapshot is final: every
     * later snapshot has the same content.
     *
     * @return an immutable copy
     */
    public FarmSnapshot snapshot() {
        FarmSnapshot.Status status;
        List<FarmEvent> eventsNow;
        synchronized (this) {
            assert checkRep();
            status = status();          // read first: once the threads ended, nothing can change
            eventsNow = List.copyOf(events);
            assert checkRep();
        }
        List<FarmSnapshot.ZoneView> views = new ArrayList<>();
        for (ZoneState z : zones) {
            views.add(new FarmSnapshot.ZoneView(
                    z.getZoneId(), z.getMoisture(), z.getTotalLiters(), z.getHistory()));
        }
        return new FarmSnapshot(status, tank.getLevel(), tank.getCapacity(), views, eventsNow);
    }

    /** Caller must hold this object's lock. */
    private FarmSnapshot.Status status() {
        if (!started) {
            return FarmSnapshot.Status.READY;
        }
        if (anyThreadAlive()) {
            return FarmSnapshot.Status.RUNNING;
        }
        return stopRequested ? FarmSnapshot.Status.STOPPED : FarmSnapshot.Status.FINISHED;
    }

    private boolean anyThreadAlive() {
        return threads.stream().anyMatch(Thread::isAlive);
    }

    private synchronized void add(FarmEvent event) {
        assert checkRep();
        events.add(event);
        assert checkRep();
    }

    /**
     * Checks the representation invariant; throws AssertionError with a message if broken.
     * Caller must hold this object's lock.
     */
    private boolean checkRep() {
        if (zones.isEmpty() || zones.size() != threads.size()) {
            throw new AssertionError("RI broken: " + zones.size() + " zones, " + threads.size() + " threads");
        }
        if (!started && (stopRequested || !events.isEmpty())) {
            throw new AssertionError("RI broken: something happened before the start");
        }
        if (events.contains(null)) {
            throw new AssertionError("RI broken: null event");
        }
        return true;
    }

    /** Turns engine callbacks (called by the zone threads) into events. */
    private final class Recorder implements EngineListener {
        @Override
        public void readingReceived(TelemetryRecord reading) {
            add(new FarmEvent(reading, null, null, Thread.currentThread().getName()));
        }

        @Override
        public void ruleFired(Ast.Rule rule, TelemetryRecord reading, Outcome outcome) {
            add(new FarmEvent(reading, rule, outcome, Thread.currentThread().getName()));
        }
    }
}
