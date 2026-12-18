package asmeta.asmeta_zeromq.registry;

import asmeta.asmeta_zeromq.common.EnvironmentSteps;
import asmeta.asmeta_zeromq.parser.CompositionParser;
import java.util.*;
import java.util.concurrent.TimeUnit;
import org.zeromq.ZContext;

public class ChoreographyLauncher extends SimulationLauncher {
    public ChoreographyLauncher(String configPath) { super(configPath); }

    @Override public void run() throws Exception {
        Properties config = readConfig(configPath);
        ChoreographyPlan plan = ChoreographyPlan.from(new CompositionParser().parse(config.getProperty("setup.setup_comp")));
        EnvironmentSteps env = new EnvironmentSteps(extractSection(config, "environment"));
        List<Process> workers = new ArrayList<>();
        try (ZContext context = new ZContext()) {
            for (String name : plan.dependencies().keySet()) workers.add(launch(name, ExecutionMode.CHOREOGRAPHED));
            ChoreographyChannel environment = new ChoreographyChannel(context, config, plan, ChoreographyPlan.ENVIRONMENT);
            env.publish((step, values) -> {
                if (workers.stream().anyMatch(p -> !p.isAlive())) throw new IllegalStateException("Worker exited during input");
                environment.publish(step, values, step == env.count());
            });
            environment.end(env.count());
            for (Process worker : workers) {
                if (!worker.waitFor(60, TimeUnit.SECONDS) || worker.exitValue() != 0)
                    throw new IllegalStateException("Worker failed to finish successfully: " + worker.pid());
            }
        } finally {
            stopRemaining(workers);
        }
    }
}
