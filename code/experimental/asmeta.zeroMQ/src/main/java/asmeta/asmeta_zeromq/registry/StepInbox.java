package asmeta.asmeta_zeromq.registry;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Buffers messages until all dependencies for a numbered step are available. */
public final class StepInbox {
    private final Set<ChoreographyPlan.Dependency> dependencies;
    private final Map<String, Map<Long, String>> messages = new HashMap<>();
    private final Map<String, Long> ends = new HashMap<>();
    private long nextStep = 1;

    public StepInbox(Set<ChoreographyPlan.Dependency> dependencies) {
        this.dependencies = new LinkedHashSet<>(dependencies);
        if (dependencies.stream().noneMatch(d -> d.delay == 0))
            throw new IllegalArgumentException("At least one current-step dependency is required");
    }

    public void receive(String source, long step, String payload) {
        if (step < 1 || payload == null) throw new IllegalArgumentException("Invalid step message");
        if (dependencies.stream().noneMatch(d -> d.source.equals(source)))
            throw new IllegalArgumentException("Unexpected source: " + source);
        Long end = ends.get(source);
        if (end != null && step > end) throw new IllegalStateException("Message after end from " + source);
        Map<Long, String> sourceMessages = messages.computeIfAbsent(source, ignored -> new HashMap<>());
        String old = sourceMessages.putIfAbsent(step, payload);
        if (old != null && !old.equals(payload)) throw new IllegalStateException("Conflicting duplicate message");
    }

    public void end(String source, long finalStep) {
        if (finalStep < 0 || dependencies.stream().noneMatch(d -> d.delay == 0 && d.source.equals(source)))
            throw new IllegalArgumentException("Unexpected end marker: " + source);
        Long old = ends.putIfAbsent(source, finalStep);
        if (old != null && old != finalStep) throw new IllegalStateException("Conflicting end marker");
    }

    public boolean ready() {
        for (ChoreographyPlan.Dependency d : dependencies) {
            long required = nextStep - d.delay;
            if (required == 0) continue;
            if (!messages.getOrDefault(d.source, Map.of()).containsKey(required)) return false;
        }
        return true;
    }

    public List<String> take() {
        if (!ready() || finished()) throw new IllegalStateException("Step is not ready");
        List<String> payloads = new ArrayList<>();
        for (ChoreographyPlan.Dependency d : dependencies) {
            long required = nextStep - d.delay;
            if (required > 0) payloads.add(messages.get(d.source).get(required));
        }
        nextStep++;
        // A message may be needed both in this step and as feedback in the next.
        for (Map.Entry<String, Map<Long, String>> entry : messages.entrySet()) {
            int maxDelay = dependencies.stream().filter(d -> d.source.equals(entry.getKey()))
                    .mapToInt(d -> d.delay).max().orElse(0);
            entry.getValue().remove(nextStep - maxDelay - 1);
        }
        return payloads;
    }

    public boolean finished() {
        Set<String> currentSources = dependencies.stream().filter(d -> d.delay == 0)
                .map(d -> d.source).collect(java.util.stream.Collectors.toSet());
        if (!ends.keySet().containsAll(currentSources)) return false;
        long finalStep = ends.get(currentSources.iterator().next());
        for (String source : currentSources)
            if (ends.get(source) != finalStep) throw new IllegalStateException("Sources ended at different steps");
        return nextStep > finalStep;
    }
}
