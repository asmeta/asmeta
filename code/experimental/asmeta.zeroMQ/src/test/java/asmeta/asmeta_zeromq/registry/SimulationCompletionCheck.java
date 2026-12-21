package asmeta.asmeta_zeromq.registry;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.regex.*;

/** Run from the project directory with main/test classes, resources and dependencies on the classpath. */
public final class SimulationCompletionCheck {
    public static void main(String[] args) throws Exception {
        Path tmp = Files.createTempDirectory("asmeta-completion");
        try {
            for (String mode : List.of("CHOREOGRAPHED", "ORCHESTRATED")) {
                run(tmp, mode, "Multi", Map.of("funcMulti", List.of(4,6,8), "funcInc", List.of(6,8,10), "funcDec", List.of(3,5,7)));
                run(tmp, mode, "BiPipe", Map.of("funcInc", List.of(5,9,14), "funcDec", List.of(4,8,13)));
                run(tmp, mode, "BiPipeFullDuplex", Map.of("funcInc", List.of(5,6,11,11,17), "funcDec", List.of(1,7,7,12,13)));
                run(tmp, mode, "Traffic", Map.of());
                run(tmp, mode, "Unsafe", Map.of());
            }
        } finally {
            Files.deleteIfExists(tmp.resolve("case.properties"));
            Files.deleteIfExists(tmp.resolve("run.log"));
            Files.delete(tmp);
        }
    }

    private static void run(Path tmp, String mode, String suffix, Map<String,List<Integer>> expected) throws Exception {
        String path = switch (suffix) {
            case "Traffic" -> "trafficLight/nopedestriannotram";
            case "Unsafe" -> "incDecMulti/zmq_config_IncDecBiPipeFullDuplex";
            default -> "incDecMulti/zmq_config_IncDec" + suffix;
        };
        String config = Files.readString(Path.of("resources/configs/" + path + ".properties"))
                .replaceAll("environment.pause=[0-9]+", "environment.pause=0");
        if (suffix.equals("BiPipeFullDuplex")) config = config.replace("2,3,4,2,6", "2,3,2,2,3");
        Files.writeString(tmp.resolve("case.properties"), config);
        Path log = tmp.resolve("run.log");
        String cp = tmp + File.pathSeparator + System.getProperty("java.class.path");
        Process process = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "-cp", cp, SimulationLauncher.class.getName(), "case.properties", mode)
                .redirectErrorStream(true).redirectOutput(log.toFile()).start();
        Set<ProcessHandle> workers = new HashSet<>();
        long start = System.nanoTime();
        try {
            while (process.isAlive() && System.nanoTime() - start < TimeUnit.SECONDS.toNanos(50)) {
                process.descendants().forEach(workers::add);
                process.waitFor(50, TimeUnit.MILLISECONDS);
            }
            String trace = Files.readString(log);
            if (process.isAlive() || process.exitValue() != 0 || workers.isEmpty()
                    || workers.stream().anyMatch(ProcessHandle::isAlive))
                throw new AssertionError(mode + " " + suffix + " failed to exit cleanly\n" + trace);
            if (suffix.equals("Traffic") || suffix.equals("Unsafe")) {
                int last = suffix.equals("Traffic") ? 10 : 5;
                List<String> names = suffix.equals("Traffic")
                        ? List.of("pedestrian", "tram", "crossManager", "controller", "trafficlightA", "trafficlightB")
                        : List.of("M1", "M2");
                if (mode.equals("CHOREOGRAPHED")) {
                    for (String name : names) for (int step = 1; step <= last; step++)
                        if (!trace.contains("[CHOREOGRAPHED] [" + name + "] Step " + step + ":"))
                            throw new AssertionError("Missing " + name + " step " + step + "\\n" + trace);
                } else for (int step = 1; step <= last; step++)
                    if (!trace.contains("[EQ2_ORCH_STEP_END] step=" + step + " "))
                        throw new AssertionError("Missing orchestration step " + step);
                if (suffix.equals("Unsafe") != trace.contains("UNSAFE"))
                    throw new AssertionError("Unexpected safety result in " + suffix + "\\n" + trace);
            }
            for (var entry : expected.entrySet()) {
                Matcher values = Pattern.compile("Out locations: \\{" + entry.getKey() + "=(-?\\d+)\\}").matcher(trace);
                List<Integer> actual = new ArrayList<>();
                while (values.find()) actual.add(Integer.valueOf(values.group(1)));
                if (!actual.equals(entry.getValue())) throw new AssertionError(mode + " " + suffix + " "
                        + entry.getKey() + ": " + actual + " expected " + entry.getValue() + "\n" + trace);
            }
            System.out.println("PASS " + mode + " " + suffix);
        } finally {
            process.descendants().forEach(workers::add);
            workers.stream().filter(ProcessHandle::isAlive).forEach(ProcessHandle::destroyForcibly);
            if (process.isAlive()) process.destroyForcibly();
        }
    }
}

