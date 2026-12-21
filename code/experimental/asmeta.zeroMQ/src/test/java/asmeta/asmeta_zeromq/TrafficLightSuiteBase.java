package asmeta.asmeta_zeromq;

import org.junit.Test;
import org.junit.FixMethodOrder;
import org.junit.runners.MethodSorters;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Tests each scenario in its own JVM so persistent ZeroMQ workers cannot block
 * the following JUnit test. Output is streamed to timestamped per-test run logs.
 */
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
public abstract class TrafficLightSuiteBase {
    private final String configDirectory;
    private final Path logDirectory;

    protected TrafficLightSuiteBase(String configDirectory) {
        this.configDirectory = configDirectory;
        this.logDirectory = Paths.get("test-orch-chor", EXECUTION_TIMESTAMP, getClass().getSimpleName());
    }

    // Fixed ZeroMQ ports: only one test may run at a time within this JVM.
    private static final Object PORT_LOCK = new Object();
    // Run each scenario once unless overridden, for example with -Dtest.runs=20.
    private static final int DEFAULT_RUNS = 1;
    private static final int RUNS = positiveRuns(System.getProperty("test.runs"), DEFAULT_RUNS);
    // One timestamped directory per JUnit suite execution (class loading).
    private static final String EXECUTION_TIMESTAMP = LocalDateTime.now()
            .format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss_SSS"));

    private static int positiveRuns(String configured, int fallback) {
        if (configured == null || configured.trim().isEmpty()) return fallback;
        try {
            int value = Integer.parseInt(configured.trim());
            if (value <= 0) throw new IllegalArgumentException("test.runs must be > 0");
            return value;
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Invalid test.runs: " + configured, e);
        }
    }
    private static final long MAX_TEST_SECONDS = 240;
    private void runAndSave(String testName, String config, String mode) throws URISyntaxException {
        runAndSave(testName, configDirectory + "/" + config, mode, RUNS);
    }

    // Number of repetitions can also be specified independently for each test.
    private void runAndSave(String testName, String config, String mode, int runs) throws URISyntaxException {
        if (runs <= 0) throw new IllegalArgumentException("runs must be > 0");
        synchronized (PORT_LOCK) {
            int timeouts = 0;
            Path testDirectory = logDirectory.resolve(testName);
            try {
                Files.createDirectories(testDirectory);
                Path summary = testDirectory.resolve(testName + "_summary.csv");
                try (BufferedWriter writer = Files.newBufferedWriter(summary, StandardCharsets.UTF_8,
                        StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING)) {
                    writer.write("run,status,logfile");
                    writer.newLine();
                    for (int run = 1; run <= runs; run++) {
                        System.out.printf("[TEST] %s - run %d/%d%n", testName, run, runs);
                        boolean success = runAndSaveExclusive(testName, config, mode, run);
                        if (!success) timeouts++;
                        writer.write(run + "," + (success ? "COMPLETED" : "TIMEOUT") + ","
                                + testName + "_run_" + run + ".txt");
                        writer.newLine();
                        writer.flush();
                    }
                }
            } catch (IOException e) {
                throw new RuntimeException("Cannot save summary for " + testName, e);
            }
            System.out.printf("[TEST SUMMARY] %s: completed=%d, timeout=%d, total=%d%n",
                    testName, runs - timeouts, timeouts, runs);
            // Report failure to JUnit only AFTER all repetitions have been attempted.
            if (timeouts > 0) {
                throw new AssertionError(testName + ": " + timeouts + " of " + runs
                        + " runs timed out. See " + testDirectory.toAbsolutePath());
            }
        }
    }

    // Returns false on timeout; cleanup always runs before the next repetition.
    private boolean runAndSaveExclusive(String testName, String config, String mode, int run) throws URISyntaxException {
        Process process = null;
        Thread logReader = null;
        List<ProcessHandle> seenWorkers = new ArrayList<>();
        Path logfile = null;
        boolean timedOut = false;
        try {
            Path testDirectory = logDirectory.resolve(testName);
            Files.createDirectories(testDirectory);
            logfile = testDirectory.resolve(testName + "_run_" + run + ".txt");
            final Path logFileForReader = logfile;
            String java = Paths.get(System.getProperty("java.home"), "bin", "java").toString();
            String classpath = System.getProperty("java.class.path");

            File location = new File(
                getClass()
                    .getProtectionDomain()
                    .getCodeSource()
                    .getLocation()
                    .toURI()
            );

            if (location.isFile()) {
                String jarDirectory = location.getParentFile().getAbsolutePath();

                classpath += File.pathSeparator
                        + jarDirectory
                        + File.separator
                        + "*";
            }
            ProcessBuilder builder = new ProcessBuilder(java, "-cp", classpath,
                    "asmeta.asmeta_zeromq.registry.SimulationLauncher", config, mode);
            builder.redirectErrorStream(true);
            process = builder.start();
            final Process child = process;

            logReader = new Thread(() -> {
                try (BufferedReader input = new BufferedReader(new InputStreamReader(
                        child.getInputStream(), StandardCharsets.UTF_8));
                     BufferedWriter output = Files.newBufferedWriter(logFileForReader, StandardCharsets.UTF_8,
                             StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING)) {
                    String line;
                    while ((line = input.readLine()) != null) {
                        System.out.println(line);
                        output.write(line);
                        output.newLine();
                        output.flush(); // file remains usable even while simulation is running
                    }
                } catch (IOException e) {
                    if (child.isAlive()) System.err.println("Log read failed for " + testName + ": " + e);

                }
            }, "log-reader-" + testName + "-" + run);
            logReader.setDaemon(true);
            logReader.start();

            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(MAX_TEST_SECONDS);
            boolean completed = false;
            while (System.nanoTime() < deadline) {
                // Remember workers while the launcher is alive, even if it exits early.
                process.toHandle().descendants().forEach(h -> {
                    if (!seenWorkers.contains(h)) seenWorkers.add(h);
                });
                if (!process.isAlive()) {
                    if (process.exitValue() != 0 || seenWorkers.stream().anyMatch(ProcessHandle::isAlive))
                        throw new AssertionError("Simulation failed or left live workers: " + logfile);
                    completed = true;
                    break;
                }
                Thread.sleep(200);
            }
            if (!completed) {
                timedOut = true;
                System.err.println("[TEST TIMEOUT] " + testName + " run " + run + " after "
                        + MAX_TEST_SECONDS + " seconds; partial log: " + logfile.toAbsolutePath());
            }
            System.out.println("[TEST LOG] " + testName + " -> " + logfile.toAbsolutePath());
            return completed;
        } catch (IOException e) {
            throw new RuntimeException("Cannot run/log " + testName, e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException("Test interrupted: " + testName, e);
        } finally {
            if (process != null) {
                // Close every worker BEFORE the next test can claim the same ports.
                process.toHandle().descendants().forEach(h -> {
                    if (!seenWorkers.contains(h)) seenWorkers.add(h);
                });
                for (ProcessHandle h : seenWorkers) if (h.isAlive()) h.destroy();
                if (process.isAlive()) process.destroy();
                try {
                    if (process.isAlive() && !process.waitFor(3, TimeUnit.SECONDS))
                        process.destroyForcibly();
                    long stopDeadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
                    for (ProcessHandle h : seenWorkers) {
                        if (h.isAlive()) {
                            long left = stopDeadline - System.nanoTime();
                            if (left > 0) h.onExit().get(left, TimeUnit.NANOSECONDS);
                        }
                    }
                } catch (Exception e) {
                    // Continue cleanup even when interrupted or a worker does not exit.
                    if (e instanceof InterruptedException) Thread.currentThread().interrupt();
                }
                for (ProcessHandle h : seenWorkers) if (h.isAlive()) h.destroyForcibly();
                if (process.isAlive()) process.destroyForcibly();
                // Do not start another test while a known worker still occupies ports.
                for (ProcessHandle h : seenWorkers) {
                    try { if (h.isAlive()) h.onExit().get(3, TimeUnit.SECONDS); }
                    catch (Exception e) { if (e instanceof InterruptedException) Thread.currentThread().interrupt(); }
                }
                if (process.isAlive() || seenWorkers.stream().anyMatch(ProcessHandle::isAlive)) {
                    throw new IllegalStateException("Cannot release all worker processes for "
                            + testName + "; stopping the suite to avoid ZeroMQ port conflicts");
                }
            }
            if (logReader != null) {
                try { logReader.join(3000); }
                catch (InterruptedException e) { Thread.currentThread().interrupt(); }
            }
            // Append the diagnostic marker only after stopping the processes and
            // waiting for the reader to flush/close the partial log.
            if (timedOut && logfile != null) {
                try {
                    Files.write(logfile,
                            ("Interrupted due to timeout" + System.lineSeparator())
                                    .getBytes(StandardCharsets.UTF_8),
                            StandardOpenOption.CREATE, StandardOpenOption.APPEND);
                    System.err.println("[TEST TIMEOUT] Interrupted due to timeout -> "
                            + logfile.toAbsolutePath());
                } catch (IOException e) {
                    throw new RuntimeException("Cannot append timeout marker to " + logfile, e);
                }
            }
        }
    }

    @Test public void cross1_orch() throws URISyntaxException { runAndSave("cross1_orch", "nopedestriannotram.properties", "ORCHESTRATED"); }
    @Test public void cross2_orch() throws URISyntaxException { runAndSave("cross2_orch", "pedestriannotram.properties", "ORCHESTRATED"); }
    @Test public void cross3_orch() throws URISyntaxException { runAndSave("cross3_orch", "nopedestriantram.properties", "ORCHESTRATED"); }
    @Test public void cross4_orch() throws URISyntaxException { runAndSave("cross4_orch", "pedestrian2notram.properties", "ORCHESTRATED"); }
    @Test public void cross5_orch() throws URISyntaxException { runAndSave("cross5_orch", "pedestriantram.properties", "ORCHESTRATED"); }
    @Test public void cross6_orch() throws URISyntaxException { runAndSave("cross6_orch", "pedestriantramtogether.properties", "ORCHESTRATED"); }
    @Test public void cross7_orch() throws URISyntaxException { runAndSave("cross7_orch", "pedestrianbeforetram.properties", "ORCHESTRATED"); }
    @Test public void cross8_orch() throws URISyntaxException { runAndSave("cross8_orch", "pedestrianaftertram.properties", "ORCHESTRATED"); }
    @Test public void cross9_orch() throws URISyntaxException { runAndSave("cross9_orch", "nopedestriantram2.properties", "ORCHESTRATED"); }
  
    @Test public void cross1_chor() throws URISyntaxException { runAndSave("cross1_chor", "nopedestriannotram.properties", "CHOREOGRAPHED"); }
    @Test public void cross2_chor() throws URISyntaxException { runAndSave("cross2_chor", "pedestriannotram.properties", "CHOREOGRAPHED"); }
    @Test public void cross3_chor() throws URISyntaxException { runAndSave("cross3_chor", "nopedestriantram.properties", "CHOREOGRAPHED"); }
    @Test public void cross4_chor() throws URISyntaxException { runAndSave("cross4_chor", "pedestrian2notram.properties", "CHOREOGRAPHED"); }
    @Test public void cross5_chor() throws URISyntaxException { runAndSave("cross5_chor", "pedestriantram.properties", "CHOREOGRAPHED"); }
    @Test public void cross6_chor() throws URISyntaxException { runAndSave("cross6_chor", "pedestriantramtogether.properties", "CHOREOGRAPHED"); }
    @Test public void cross7_chor() throws URISyntaxException { runAndSave("cross7_chor", "pedestrianbeforetram.properties", "CHOREOGRAPHED"); }
    @Test public void cross8_chor() throws URISyntaxException { runAndSave("cross8_chor", "pedestrianaftertram.properties", "CHOREOGRAPHED"); }
    @Test public void cross9_chor() throws URISyntaxException { runAndSave("cross9_chor", "nopedestriantram2.properties", "CHOREOGRAPHED"); }
}
