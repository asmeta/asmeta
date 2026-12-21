package asmeta.asmeta_zeromq.registry;

import asmeta.asmeta_zeromq.ast.*;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** Derives per-model dependencies using the same operator semantics as OrchestrationVisitor. */
public final class ChoreographyPlan {
    public static final String ENVIRONMENT = "__environment__";

    public static final class Dependency {
        public final String source;
        public final int delay;

        Dependency(String source, int delay) {
            this.source = source;
            this.delay = delay;
        }

        @Override public boolean equals(Object other) {
            if (!(other instanceof Dependency)) return false;
            Dependency d = (Dependency) other;
            return delay == d.delay && source.equals(d.source);
        }

        @Override public int hashCode() { return Objects.hash(source, delay); }
        @Override public String toString() { return source + "@-" + delay; }
    }

    private final Map<String, Set<Dependency>> dependencies = new LinkedHashMap<>();

    public static ChoreographyPlan from(ISimulationNode root) {
        ChoreographyPlan plan = new ChoreographyPlan();
        plan.visit(root, Collections.singleton(new Dependency(ENVIRONMENT, 0)));
        return plan;
    }

    public Map<String, Set<Dependency>> dependencies() {
        Map<String, Set<Dependency>> copy = new LinkedHashMap<>();
        dependencies.forEach((name, deps) -> copy.put(name, Collections.unmodifiableSet(deps)));
        return Collections.unmodifiableMap(copy);
    }

    private Set<Dependency> visit(ISimulationNode node, Set<Dependency> input) {
        if (node instanceof ModelNode) {
            String name = ((ModelNode) node).getModelName();
            if (ENVIRONMENT.equals(name) || dependencies.putIfAbsent(name, new LinkedHashSet<>(input)) != null)
                throw new IllegalArgumentException("Duplicate or reserved model name: " + name);
            return Collections.singleton(new Dependency(name, 0));
        }
        if (node instanceof PipeNode) {
            PipeNode n = (PipeNode) node;
            return visit(n.getRightChild(), visit(n.getLeftChild(), input));
        }
        if (node instanceof ParallelNode) {
            ParallelNode n = (ParallelNode) node;
            return union(visit(n.getLeftChild(), input), visit(n.getRightChild(), input));
        }
        if (node instanceof HalfBiPipeNode) {
            HalfBiPipeNode n = (HalfBiPipeNode) node;
            Set<Dependency> left = visit(n.getLeftChild(), union(input, previous(outputs(n.getRightChild()))));
            Set<Dependency> right = visit(n.getRightChild(), union(input, left));
            return union(left, right);
        }
        if (node instanceof FullBiPipeNode) {
            FullBiPipeNode n = (FullBiPipeNode) node;
            Set<Dependency> left = visit(n.getLeftChild(), union(input, previous(outputs(n.getRightChild()))));
            Set<Dependency> right = visit(n.getRightChild(), union(input, previous(outputs(n.getLeftChild()))));
            return union(left, right);
        }
        throw new IllegalArgumentException("Unsupported composition node: " + node);
    }

    private static Set<Dependency> outputs(ISimulationNode node) {
        if (node instanceof ModelNode)
            return Collections.singleton(new Dependency(((ModelNode) node).getModelName(), 0));
        if (node instanceof PipeNode) return outputs(((PipeNode) node).getRightChild());
        if (node instanceof ParallelNode) {
            ParallelNode n = (ParallelNode) node;
            return union(outputs(n.getLeftChild()), outputs(n.getRightChild()));
        }
        if (node instanceof HalfBiPipeNode) {
            HalfBiPipeNode n = (HalfBiPipeNode) node;
            return union(outputs(n.getLeftChild()), outputs(n.getRightChild()));
        }
        if (node instanceof FullBiPipeNode) {
            FullBiPipeNode n = (FullBiPipeNode) node;
            return union(outputs(n.getLeftChild()), outputs(n.getRightChild()));
        }
        throw new IllegalArgumentException("Unsupported composition node: " + node);
    }

    private static Set<Dependency> previous(Set<Dependency> current) {
        Set<Dependency> result = new LinkedHashSet<>();
        for (Dependency d : current) result.add(new Dependency(d.source, 1));
        return result;
    }

    private static Set<Dependency> union(Set<Dependency> a, Set<Dependency> b) {
        Set<Dependency> result = new LinkedHashSet<>(a);
        result.addAll(b);
        return result;
    }
}
