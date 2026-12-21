package asmeta.asmeta_zeromq.registry;

import asmeta.asmeta_zeromq.common.EnvironmentSteps;
import asmeta.asmeta_zeromq.ast.ISimulationNode;
import asmeta.asmeta_zeromq.parser.CompositionParser;
import org.zeromq.ZContext;
import org.zeromq.ZMQ;

import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

public class OrchestrationLauncher extends SimulationLauncher {

    public OrchestrationLauncher(String configPath) {
        super(configPath);
    }

    @Override
    public void run() throws Exception {
        Properties systemConfig = readConfig(configPath);
        String formula = systemConfig.getProperty("setup.setup_comp");

        CompositionParser parser = new CompositionParser();
        ISimulationNode astRoot = parser.parse(formula);

        List<String> modelsToSpawn = new ArrayList<>(ChoreographyPlan.from(astRoot).dependencies().keySet());
        List<Process> activeProcesses = new ArrayList<>();

        try {
            for (String model : modelsToSpawn) activeProcesses.add(launch(model, ExecutionMode.ORCHESTRATED));

            try (ZContext context = new ZContext()) {
               //sends commands to the models
                ZMQ.Socket orchPub = context.createSocket(org.zeromq.SocketType.PUB);
                orchPub.bind("tcp://*:5550");
                //receives responses from the models
                ZMQ.Socket orchSub = context.createSocket(org.zeromq.SocketType.SUB);
                orchSub.bind("tcp://*:5551");
                orchSub.subscribe("".getBytes(ZMQ.CHARSET));

                ConcurrentHashMap<String, String> mailbox = new ConcurrentHashMap<>();
                Thread receiverThread = new Thread(() -> {
                    while (!Thread.currentThread().isInterrupted()) {
                        String topic = orchSub.recvStr(ZMQ.DONTWAIT);
                        if (topic != null) {
                            String payload = orchSub.recvStr();
                            mailbox.put(topic, payload);
                        } else {
                            try { Thread.sleep(5); } catch (InterruptedException e) { break; }
                        }
                    }
                });

                receiverThread.start();
                try {
                    ConcurrentHashMap<String, String> bootstrapState = new ConcurrentHashMap<>();

                    int expectedBootstraps = countModelsWithInitialOutputs(systemConfig, modelsToSpawn);
                    long handshakeStart = System.currentTimeMillis();
                    final long HANDSHAKE_TIMEOUT_MS = 15000;

                    while (bootstrapState.size() < expectedBootstraps
                            || modelsToSpawn.stream().anyMatch(model -> !mailbox.containsKey("READY_" + model))) {

                        synchronized (orchPub) {
                            orchPub.sendMore("CMD:READY");
                            orchPub.send("READY");
                        }

                        for (String key : mailbox.keySet()) {
                            if (key.startsWith("BOOTSTRAP_")) {
                                bootstrapState.put(key, mailbox.get(key));
                            }
                        }

                        if (System.currentTimeMillis() - handshakeStart > HANDSHAKE_TIMEOUT_MS) {

                            throw new IllegalStateException("Timed out waiting for model readiness");
                        }

                        Thread.sleep(100);
                    }
                    System.out.println("[Orchestrator] Handshake completed: " + bootstrapState.size()
                                     + "/" + expectedBootstraps);

                    OrchestrationVisitor visitor = new OrchestrationVisitor(orchPub, mailbox, bootstrapState);

                    EnvironmentSteps env = new EnvironmentSteps(extractSection(systemConfig, "environment"));
                    var windows = new java.util.concurrent.LinkedBlockingQueue<java.util.Map<String,String>>();
                    var producer = java.util.concurrent.Executors.newSingleThreadExecutor();
                    try {
                        var feeding = producer.submit(() -> {
                            env.publish((step, values) -> windows.add(values));
                            return null;
                        });
                        var gson = new com.google.gson.Gson();
                        for (int stepCorrente = 1; stepCorrente <= env.count(); stepCorrente++) {
                            java.util.Map<String,String> values;
                            while ((values = windows.poll(200, TimeUnit.MILLISECONDS)) == null) {
                                if (feeding.isDone()) feeding.get();
                            }
                            List<String> envData = List.of(gson.toJson(values));
                            visitor.resetStepTracking();
                            long compositionStepStartNanos = System.nanoTime();
                            try {
                                astRoot.accept(visitor, envData);
                            } catch (OrchestrationVisitor.UnsafeExecutionException e) {

                                java.util.List<String> toRollback = visitor.getCommittedThisStep();
                                System.err.println("[Orchestrator] STEP " + stepCorrente
                                                 + " UNSAFE -> targeted rollback of: " + toRollback);

                                synchronized (orchPub) {
                                    for (String model : toRollback) {
                                        orchPub.sendMore("CMD_" + model);
                                        orchPub.send("{\"cmd\":\"ROLLBACK\"}");
                                    }
                                }
                                continue;
                            } finally {
                                long stepEndNanos = System.nanoTime();
                                java.time.Instant now = java.time.Instant.now();

                                long endEpochNs =
                                        now.getEpochSecond() * 1_000_000_000L
                                        + now.getNano();

                                double stepWallMs =
                                        (stepEndNanos - compositionStepStartNanos) / 1_000_000.0;

                                System.out.printf(java.util.Locale.ROOT,
                                        "[ORCHESTRATED] Step %d: %.4f ms | pollingSum=%.4f ms | responseSum=%.4f ms | responses=%d%n",
                                        stepCorrente, stepWallMs, visitor.getPollingMs(),
                                        visitor.getResponseMs(), visitor.getResponseCount());

                                System.out.printf(
                                        "[EQ2_ORCH_STEP_END] step=%d epochNs=%d%n",
                                        stepCorrente, endEpochNs);
                            }

                        }
                        feeding.get();
                    } finally {
                        producer.shutdownNow();
                        producer.awaitTermination(5, TimeUnit.SECONDS);
                    }
                    orchPub.sendMore("CMD:STOP");
                    orchPub.send("STOP");
                    for (Process worker : activeProcesses) {
                        if (!worker.waitFor(10, TimeUnit.SECONDS) || worker.exitValue() != 0)
                            throw new IllegalStateException("Worker failed to stop: " + worker.pid());
                    }
                } finally {
                    receiverThread.interrupt();
                    receiverThread.join();
                }
            }
        } finally {
            stopRemaining(activeProcesses);
        }
    }

    private int countModelsWithInitialOutputs(Properties systemConfig, List<String> modelNames) {
        int count = 0;
        for (String model : modelNames) {
            String key = model + ".INITIAL_OUTPUTS";
            String val = systemConfig.getProperty(key);
            if (val != null && !val.trim().isEmpty()) {
                count++;
            }
        }
        return count;
    }

}
