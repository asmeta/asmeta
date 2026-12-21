package org.asmeta.cbdcomposer.cli;

import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

import org.junit.FixMethodOrder;
import org.junit.Test;
import org.junit.runners.MethodSorters;

/** Common traffic-light scenarios. Override the suite default with -Dtest.runs=N. */
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
public abstract class TrafficLightSuiteBase {
    private static final Object LOG_LOCK = new Object();
    private static final String EXECUTION_TIMESTAMP = LocalDateTime.now()
            .format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss_SSS"));

    private final Path scriptDirectory;
    private final Path logDirectory;
    private final int runs;

    protected TrafficLightSuiteBase(String scriptDirectory, int defaultRuns) {
        this.scriptDirectory = Paths.get(scriptDirectory);
        this.logDirectory = Paths.get("test-asmetacomp", EXECUTION_TIMESTAMP, getClass().getSimpleName());
        this.runs = positiveRuns(System.getProperty("test.runs"), defaultRuns);
    }

    private static int positiveRuns(String configured, int fallback) {
        if (configured == null || configured.trim().isEmpty()) return fallback;
        try {
            int count = Integer.parseInt(configured.trim());
            if (count <= 0) throw new IllegalArgumentException("test.runs must be > 0");
            return count;
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Invalid test.runs: " + configured, e);
        }
    }

    private void runAndLog(String testName, String filename) {
        String script = scriptDirectory.resolve(filename).toString();
        // System.out and System.err are global to this JVM: never capture two runs at once.
        synchronized (LOG_LOCK) {
            for (int run = 1; run <= runs; run++) {
                runOnce(testName, script, run);
            }
        }
    }

    private void runOnce(String testName, String script, int run) {
        final Path logFile = logDirectory.resolve(testName)
                .resolve(testName + "_run_" + run + ".txt");
        try {
            Files.createDirectories(logFile.getParent());
        } catch (IOException e) {
            throw new IllegalStateException("Cannot create log directory: " + logFile.getParent(), e);
        }

        final PrintStream originalOut = System.out;
        final PrintStream originalErr = System.err;
        // A single file stream is shared by stdout and stderr to preserve their output
        // as closely as possible. Writes are synchronized by PrintStream/file locking.
        try (FileOutputStream file = new FileOutputStream(logFile.toFile());
             PrintStream teeOut = new PrintStream(new TeeOutputStream(originalOut, file), true, "UTF-8");
             PrintStream teeErr = new PrintStream(new TeeOutputStream(originalErr, file), true, "UTF-8")) {

            System.setOut(teeOut);
            System.setErr(teeErr);
            try {
                System.out.printf("[TEST] %s - run %d/%d%n", testName, run, runs);
                ComposerCLI comp = new ComposerCLI(script, true);
                comp.runcomposition();
                System.out.printf("[TEST] %s - run %d/%d completed%n", testName, run, runs);
            } finally {
                System.out.flush();
                System.err.flush();
                System.setOut(originalOut);
                System.setErr(originalErr);
            }
        } catch (IOException e) {
            throw new IllegalStateException("Cannot write test log: " + logFile, e);
        }
        originalOut.println("[TEST LOG] " + logFile.toAbsolutePath());
    }

    /** Forward writes to the original console and a file without closing either. */
    private static final class TeeOutputStream extends OutputStream {
        private final OutputStream console;
        private final OutputStream file;

        private TeeOutputStream(OutputStream console, OutputStream file) {
            this.console = console;
            this.file = file;
        }

        @Override
        public synchronized void write(int b) throws IOException {
            console.write(b);
            synchronized (file) { file.write(b); }
        }

        @Override
        public synchronized void write(byte[] bytes, int offset, int length) throws IOException {
            console.write(bytes, offset, length);
            synchronized (file) { file.write(bytes, offset, length); }
        }

        @Override
        public synchronized void flush() throws IOException {
            console.flush();
            synchronized (file) { file.flush(); }
        }

        @Override
        public void close() throws IOException {
            flush(); // Do not close System.out, System.err, or the shared file here.
        }
    }


    @Test
    public void cross1() {
        runAndLog("cross1", "nopedestriannotram.asmsh");
    }

    @Test
    public void cross2() {
        runAndLog("cross2", "pedestriannotram.asmsh");
    }

    @Test
    public void cross3() {
        runAndLog("cross3", "nopedestriantram.asmsh");
    }

    @Test
    public void cross4() {
        runAndLog("cross4", "pedestrian2notram.asmsh");
    }

    @Test
    public void cross5() {
        runAndLog("cross5", "pedestriantram.asmsh");
    }

    @Test
    public void cross6() {
        runAndLog("cross6", "pedestriantramtogether.asmsh");
    }

    @Test
    public void cross7() {
        runAndLog("cross7", "pedestrianbeforetram.asmsh");
    }

    @Test
    public void cross8() {
        runAndLog("cross8", "pedestrianaftertram.asmsh");
    }

    @Test
    public void cross9() {
        runAndLog("cross9", "nopedestriantram2.asmsh");
    }
      
}
