package asmeta.asmeta_zeromq.common;

import asmeta.asmeta_zeromq.registry.SimulationLauncher;

/** Standalone environment publisher retained for existing launch configurations. */
public class environment {
    private static String configPath;
    public environment(String path) { configPath = path; }

    public static void main(String[] args) {
        if (args.length != 1) throw new IllegalArgumentException("Expected a configuration resource");
        configPath = args[0];
        runEnvironment();
    }

    public static void runEnvironment() {
        var config = SimulationLauncher.readConfig(configPath);
        var steps = new EnvironmentSteps(SimulationLauncher.extractSection(config, "environment"));
        try {
            steps.publish((step, values) -> {});
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
