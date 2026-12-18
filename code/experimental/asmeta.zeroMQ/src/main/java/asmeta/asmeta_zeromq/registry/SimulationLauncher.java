package asmeta.asmeta_zeromq.registry;

import java.io.*;
import java.util.*;

public abstract class SimulationLauncher {

    public enum ExecutionMode {
        CHOREOGRAPHED,
        ORCHESTRATED;

        public static ExecutionMode parse(String s) {
            if (s == null) {
                throw new IllegalArgumentException("Execution mode is null");
            }
            return ExecutionMode.valueOf(s.trim().toUpperCase());
        }
    }

    protected String configPath;

    public SimulationLauncher(String configPath) {
        this.configPath = configPath;
    }

    public static SimulationLauncher create(String configPath, ExecutionMode mode) {
        switch (mode) {
            case CHOREOGRAPHED:
                return new ChoreographyLauncher(configPath);
            case ORCHESTRATED:
                return new OrchestrationLauncher(configPath);
            default:
                throw new IllegalArgumentException("Unsupported mode: " + mode);
        }
    }


    public static void main(String[] args) {
        if (args.length < 2) {
            System.err.println(
                "Usage: java " + SimulationLauncher.class.getName()
                + " <configPath> <CHOREOGRAPHED|ORCHESTRATED>");
            System.err.println(
                "Example: java " + SimulationLauncher.class.getName()
                + " configs/FILENAME.properties ORCHESTRATED");
            System.exit(1);
        }

        String configPath = args[0];
        try {
            ExecutionMode mode = ExecutionMode.parse(args[1]);
            System.out.println("[SimulationLauncher] config = " + configPath);
            System.out.println("[SimulationLauncher] mode   = " + mode);
            SimulationLauncher.create(configPath, mode).run();
        } catch (Exception e) {
            e.printStackTrace();
            System.exit(2);
        }
    }


    public abstract void run() throws Exception;

    public static Properties readConfig(String path) {
        try (InputStream input = SimulationLauncher.class.getClassLoader().getResourceAsStream(path)) {
            if (input == null) throw new IOException("Missing classpath resource " + path);
            Properties config = new Properties();
            config.load(input);
            return config;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    protected Process launch(String model, ExecutionMode mode) throws Exception {
        File location = new File(SimulationLauncher.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        String cp = System.getProperty("java.class.path");
        if (location.isFile()) cp += File.pathSeparator + new File(location.getParentFile(), "*");
        return new ProcessBuilder(new File(System.getProperty("java.home"), "bin/java").getPath(),
                "-cp", cp, ModelProcess.class.getName(), configPath, model, mode.name(), "NONE", "NONE")
                .inheritIO().start();
    }

    protected static void stopRemaining(List<Process> processes) throws InterruptedException {
        for (Process p : processes) if (p.isAlive()) p.destroyForcibly();
        for (Process p : processes) if (!p.waitFor(5, java.util.concurrent.TimeUnit.SECONDS))
            throw new IllegalStateException("Worker still alive: " + p.pid());
    }

    public static Properties extractSection(Properties globalConfig, String modelName) {
        Properties modelProperties = new Properties();
        String modelPrefix = modelName + ".";
        for (String key : globalConfig.stringPropertyNames()) {
            if (key.startsWith("common.")) modelProperties.put(key.substring(7), globalConfig.getProperty(key));
        }
        for (String propertyKey : globalConfig.stringPropertyNames()) {
            if (propertyKey.startsWith(modelPrefix)) {
                modelProperties.put(propertyKey.substring(modelPrefix.length()), globalConfig.getProperty(propertyKey));

            }
        }
        return modelProperties;
    }
}



