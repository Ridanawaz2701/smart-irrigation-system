package irrigation;

import irrigation.dsl.ParseResult;
import irrigation.dsl.PolicyLoader;
import irrigation.engine.PolicyEngine;
import irrigation.engine.SensorSimulator;
import irrigation.engine.ZoneAgentWorker;
import irrigation.model.ActionLog;
import irrigation.model.WaterTank;
import irrigation.model.ZoneState;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Smart Irrigation Agent - program entry point.
 *
 * <p>Usage: {@code Main [policy-file]} (default: rules/farm.rules)
 *
 * <p>Steps: 1) read the policy file, 2) parse it into rules (errors are reported, not fatal),
 * 3) start one thread per zone, 4) wait for all threads, 5) print a summary and check that
 * no water was lost or invented.
 */
public final class Main {

    private static final String DEFAULT_FILE = "rules/farm.rules";
    private static final String BUILT_IN_POLICY =
            "IF moisture < 30 THEN IRRIGATE 20;\n"
          + "IF temperature >= 46 THEN ALERT \"Very hot\";\n";

    private static final int TANK_LITERS = 100;
    private static final int READINGS_PER_ZONE = 8;
    private static final long DELAY_MILLIS = 150;

    private Main() { }

    /**
     * Runs the simulation.
     *
     * @param args optional: path of a policy file
     * @throws InterruptedException if the main thread is interrupted while waiting
     */
    public static void main(String[] args) throws InterruptedException {
        // Make "assert checkRep();" active even when the program is started without -ea.
        // This must happen BEFORE the model classes are loaded.
        Main.class.getClassLoader().setDefaultAssertionStatus(true);

        // 1) read the policy file (fall back to a built-in policy if it cannot be read)
        String file = args.length > 0 ? args[0] : DEFAULT_FILE;
        String source;
        try {
            source = Files.readString(Path.of(file));
            System.out.println("Policy file: " + file);
        } catch (IOException e) {
            System.out.println("Could not read '" + file + "'. Using the built-in policy.");
            source = BUILT_IN_POLICY;
        }

        // 2) parse it
        ParseResult result = PolicyLoader.parse(source);
        if (!result.errors().isEmpty()) {
            System.out.println("\nProblems found in the policy (those rules are skipped):");
            for (String error : result.errors()) {
                System.out.println("  ! " + error);
            }
        }
        if (result.rules().isEmpty()) {
            System.out.println("\nNo valid rules, nothing to run. Fix the policy file and try again.");
            return;
        }
        System.out.println("\nActive rules:");
        result.rules().forEach(r -> System.out.println("  line " + r.line() + ": " + r));

        // 3) set up shared objects, zones and threads
        WaterTank tank = new WaterTank(TANK_LITERS);
        ActionLog log = new ActionLog(System.out);
        int[] startMoisture = {60, 45, 70};
        List<ZoneState> zones = new ArrayList<>();
        List<Thread> threads = new ArrayList<>();
        for (int i = 0; i < startMoisture.length; i++) {
            String id = "zone" + (i + 1);
            ZoneState zone = new ZoneState(id, startMoisture[i]);
            zones.add(zone);
            PolicyEngine engine = new PolicyEngine(result.rules(), zone, tank, log);
            SensorSimulator sensor = new SensorSimulator(id, 1000L + i);
            ZoneAgentWorker worker = new ZoneAgentWorker(zone, sensor, engine, READINGS_PER_ZONE, DELAY_MILLIS);
            threads.add(new Thread(worker, "worker-" + id));
        }
        System.out.println("\nStarting " + threads.size() + " zone agents (tank = " + TANK_LITERS + " L)...\n");
        for (Thread t : threads) {
            t.start();
        }

        // 4) wait for all of them
        for (Thread t : threads) {
            t.join();
        }

        // 5) summary + consistency check
        System.out.println("\n=== Summary ===");
        int zoneTotal = 0;
        for (ZoneState z : zones) {
            System.out.println("  " + z);
            zoneTotal += z.getTotalLiters();
        }
        int drawn = tank.getCapacity() - tank.getLevel();
        System.out.println("  tank: " + tank.getLevel() + " / " + tank.getCapacity() + " L left");
        System.out.println(zoneTotal == drawn
                ? "  Water accounting OK: " + drawn + " L left the tank and " + zoneTotal + " L reached the zones."
                : "  WATER ACCOUNTING ERROR: tank lost " + drawn + " L but zones got " + zoneTotal + " L");
    }
}
