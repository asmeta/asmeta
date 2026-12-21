package asmeta.asmeta_zeromq.common;

import java.util.*;

public final class EnvironmentSteps {
    private final Map<String,List<String>> series = new LinkedHashMap<>();
    private final String address;
    private final int count;
    public final int pauseMillis;

    public EnvironmentSteps(Properties properties) {
        address = properties.getProperty("address");
        for (String name : properties.getProperty("env_functions", "").split(",")) {
            String key = name.trim();
            if (properties.containsKey(key)) add(key, properties);
            else properties.stringPropertyNames().stream().sorted()
                    .filter(k -> k.startsWith(key + "(") && k.endsWith(")"))
                    .forEach(k -> add(k, properties));
        }
        count = series.values().stream().mapToInt(List::size).max().orElse(0);
        pauseMillis = Integer.parseInt(properties.getProperty("pause", "1000"));
        if (pauseMillis < 0) throw new IllegalArgumentException("Negative environment pause");
    }

    /** Publish the legacy per-function topics and deliver each complete window once. */
    public void publish(java.util.function.BiConsumer<Integer,Map<String,String>> consumer) throws InterruptedException {
        var gson = new com.google.gson.Gson();
        try (var context = new org.zeromq.ZContext()) {
            var publisher = context.createSocket(org.zeromq.SocketType.PUB);
            publisher.bind(address);
            series.forEach((key, values) -> System.out.println("Function: " + key + " values: " + values));
            Thread.sleep(1000);
            for (int step = 1; step <= count; step++) {
                if (step > 1) Thread.sleep(pauseMillis);
                Map<String,String> window = values(step);
                long start = System.nanoTime();
                System.out.println("Step: " + (step - 1));
                System.out.printf("[EQ2_ENV_START] step=%d epochNs=%d%n", step, epochNanos());
                window.forEach((key,value) -> {
                    publisher.sendMore(key);
                    publisher.send(gson.toJson(Map.of(key,value)));
                    System.out.println("Sent " + key + " value " + value + " to " + address + " at topic " + key);
                });
                consumer.accept(step, window);
                System.out.printf("[EQ2_ENV_END] step=%d epochNs=%d publishDurationNs=%d%n",
                        step, epochNanos(), System.nanoTime() - start);
            }
        }
    }

    private static long epochNanos() {
        var now = java.time.Instant.now();
        return now.getEpochSecond() * 1_000_000_000L + now.getNano();
    }

    private void add(String key, Properties properties) {
        series.put(key, Arrays.asList(properties.getProperty(key).split(",")));
    }

    public int count() { return count; }

    public Map<String,String> values(int step) {
        Map<String,String> result = new LinkedHashMap<>();
        series.forEach((key, values) -> {
            if (step <= values.size()) result.put(key, values.get(step - 1));
        });
        return result;
    }
}

