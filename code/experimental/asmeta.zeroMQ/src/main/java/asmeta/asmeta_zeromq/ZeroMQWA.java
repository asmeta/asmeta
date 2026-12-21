package asmeta.asmeta_zeromq;

//import java.io.IOException;
//import java.io.InputStream;
import asmeta.asmeta_zeromq.registry.*;
import asmeta.asmeta_zeromq.parser.CompositionParser;
import asmeta.asmeta_zeromq.common.EnvironmentSteps;
import java.lang.reflect.Type;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Properties;
import java.util.Set;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.asmeta.runtime_container.Esit;
import org.asmeta.runtime_container.RunOutput;
import org.asmeta.runtime_container.SimulationContainer;
import org.asmeta.simulator.Environment;
import org.zeromq.SocketType;
import org.zeromq.ZContext;
import org.zeromq.ZMQ;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

public class ZeroMQWA {

    private static final Logger logger = LogManager.getLogger(ZeroMQWA.class);

    // Wall-clock timestamps allow matching local completions with environment
    // input windows on a single host; monotonic time measures local durations.
    private static long eq2EpochNanos() {
        Instant now = Instant.now();
        return now.getEpochSecond() * 1_000_000_000L + now.getNano();
    }

 //Section prefix in the unified file
    private String sectionPrefix;    
    private final String CONFIG_FILE_PATH = "in-memory-config";
    private String RUNTIME_MODEL_PATH;
    private String ZMQ_PUB_SOCKET;
    private String ZMQ_SUB_CONNECT_ADDRESSES;
    private String ASM_ENVIRONMENT_ADDRESS;
    private List<String> ASM_ENVIRONMENT_FUNCTIONS;
    private Map<String, String> INITIAL_OUTPUTS; 
    private List<String> CONSOLE_INPUT_FUNCTIONS;
    private String HOST;              

    
    // Core components
    private SimulationContainer  sim;
    private ZMQ.Socket publisher;
    private final List<ZMQ.Socket> subscribers = new ArrayList<>();
    private Properties properties;
    private Gson gson;
    private Type mapStringStringType;

    // Other instance variables
    private int asmId;
    private Set<String> requiredMonitored;
    private Map<String, String> currentMonitoredValues;
    private Map<String, Object> lastSafeOutput = new HashMap<>();
    private boolean isForkJoinMode = false;

    private boolean lastStepWasSafe = true;
    //choreographed and orchestrated
    private String executionMode; 
    private String myPubTopic;    
    private List<String> mySubTopics;
    private Map<String, Object> previousOutvalues = new HashMap<>();
    

    public ZeroMQWA(Properties config, String sectionPrefix) {
    	this.requiredMonitored = new HashSet<>();
        this.gson = new Gson();
        this.currentMonitoredValues = new HashMap<>();
        this.mapStringStringType = new TypeToken<Map<String, String>>() {}.getType();
        this.properties = config;
        this.sectionPrefix = sectionPrefix;
        this.isForkJoinMode = Boolean.parseBoolean(config.getProperty("FORKJOIN_MODE", "false"));

        try {        	
        	// Reading basic parameters
            this.RUNTIME_MODEL_PATH = config.getProperty("RUNTIME_MODEL_PATH");
            this.ZMQ_PUB_SOCKET = config.getProperty("ZMQ_PUB_SOCKET");
            this.ASM_ENVIRONMENT_ADDRESS = config.getProperty("ASM_ENVIRONMENT_ADDRESS");
            this.HOST = config.getProperty("HOST", "127.0.0.1");
            
            
         // Initial outputs per bootstrap publish (CHOREOGRAPHED)
            String initialOutputsStr = config.getProperty("INITIAL_OUTPUTS", "");
            this.INITIAL_OUTPUTS = new HashMap<>();
            if (!initialOutputsStr.isEmpty()) {

            	for (String pair : splitRespectingBrackets(initialOutputsStr, ',')) {
                    String trimmed = pair.trim();
                    if (trimmed.isEmpty()) continue;
                    int eqIdx = trimmed.indexOf('=');
                    if (eqIdx > 0 && eqIdx < trimmed.length() - 1) {
                        String key = trimmed.substring(0, eqIdx).trim();
                        String value = trimmed.substring(eqIdx + 1).trim();
                        this.INITIAL_OUTPUTS.put(key, value);
                    } else {
                    }
                }
	
            }

            String subAddresses = config.getProperty("ZMQ_SUB_CONNECT_ADDRESSES", "");
            this.ZMQ_SUB_CONNECT_ADDRESSES = "null".equalsIgnoreCase(subAddresses.trim()) ? "" : subAddresses.trim();
            
            // environment functions
            String envFuncs = config.getProperty("ASM_ENVIRONMENT_FUNCTIONS", "");
            this.ASM_ENVIRONMENT_FUNCTIONS = envFuncs.isEmpty() ? new ArrayList<>() : Arrays.asList(envFuncs.split(","));
            
            String consoleInputs = config.getProperty("CONSOLE_INPUT_FUNCTIONS");
            if (consoleInputs == null || consoleInputs.trim().isEmpty()) {
                this.CONSOLE_INPUT_FUNCTIONS = null;
            } else {

                this.CONSOLE_INPUT_FUNCTIONS = new ArrayList<>();
                for (String token : splitRespectingBrackets(consoleInputs, ',')) {
                    this.CONSOLE_INPUT_FUNCTIONS.add(token.trim());
                }
            }

            this.executionMode = config.getProperty("execution_mode", "LEGACY"); 
            
            if ("CHOREOGRAPHED".equals(this.executionMode)) {
                this.myPubTopic = config.getProperty("calculated_pub_topic");
                String subs = config.getProperty("calculated_sub_topics");
                this.mySubTopics = (subs != null && !subs.isEmpty()) 
                                   ? Arrays.asList(subs.split(";")) 
                                   : new ArrayList<>();
            }
        	       	        	       	
            // Initialize ASM
            this.asmId = this.initializeAsm(this.RUNTIME_MODEL_PATH);

        } catch (Exception e) {
            logger.fatal("CRITICAL ERROR initializing zeroMQW from in-memory config for '{}': {}", this.sectionPrefix, e.getMessage(), e);
            throw new RuntimeException(e); 
        }
    }
  
    /////////////////////////////////////////////////////////////////////////////////////////
    private int initializeAsm(String modelPath) throws Exception {

        //sim = new SimulationContainer(Environment.TimeMngt.use_java_time);
    	sim = new SimulationContainer();
        sim.init(1);

        int currentAsmId = sim.startExecution(modelPath);
        if (currentAsmId < 0) {
            logger.error("Starting ASM model failed: negative id received ({})", currentAsmId);
            throw new Exception("Starting ASM model failed: negative id received ( " + currentAsmId + " )");
        }
        logger.info("Started ASM Model successfully! Model path: {} with ID: {}", modelPath, currentAsmId);
                    
        this.requiredMonitored.addAll(sim.getMonitored(modelPath));
        if (this.requiredMonitored.isEmpty()) {
            logger.warn("No required monitored vars specified in the model '{}'", modelPath);
        } else {
            logger.info("Required monitored vars for model ID {}: {}", currentAsmId, this.requiredMonitored);
        }
        return currentAsmId;
    }
   
    /////////////////////////////////////////////////////////////////////////////////////////    
 //initializeZmqSockets
    private void initializeZmqSockets(ZContext context) {
 //       logger.info("Initializing ZeroMQ sockets...");
        subscribers.clear();

        // PUB socket configuration
        if (this.ZMQ_PUB_SOCKET != null && !this.ZMQ_PUB_SOCKET.isEmpty()) {
            publisher = context.createSocket(SocketType.PUB);
            publisher.bind(this.ZMQ_PUB_SOCKET);
            //logger.info("PUB Socket bound to Address: {}", this.ZMQ_PUB_SOCKET);
        } else {
            //logger.error("ZMQ_PUB_SOCKET not defined for this model!");
        }
        
     // SUB socket configuration
        if (this.isForkJoinMode) {
            // If we are in ForkJoin, we don't connect to the environment or the other models.
            // We ONLY connect to the Orchestrator to receive commands
            try {
                ZMQ.Socket orchSub = context.createSocket(SocketType.SUB);
                orchSub.connect("tcp://127.0.0.1:5556"); //address of the Orchestrator
                orchSub.subscribe("ORCH_CMD".getBytes(ZMQ.CHARSET)); // We just listen to the commands
                subscribers.add(orchSub);
                //logger.info("[{}] ForkJoin mode ON. Connected to Orchestrator on tcp://127.0.0.1:5556", sectionPrefix);
            } catch (Exception e) {
                logger.error("Error connecting to Orchestrator: {}", e.getMessage());
            }

        } else {
        
        // SUB socket configuration
        if (this.ZMQ_SUB_CONNECT_ADDRESSES != null && !this.ZMQ_SUB_CONNECT_ADDRESSES.isEmpty()) {
            String[] subAddresses = this.ZMQ_SUB_CONNECT_ADDRESSES.split(",");
           // logger.info("Attempting to create and connect {} SUB socket(s)...", subAddresses.length);

            for (String addr : subAddresses) {
                String trimmedAddr = addr.trim();
                if (!trimmedAddr.isEmpty()) {
                    try {
                        ZMQ.Socket sub = context.createSocket(SocketType.SUB);
                        sub.connect(trimmedAddr);
                        sub.subscribe("".getBytes(ZMQ.CHARSET));
                        
                        if ("CHOREOGRAPHED".equals(this.executionMode) && this.mySubTopics != null && !this.mySubTopics.isEmpty()) {
                            for (String topic : this.mySubTopics) {
                                sub.subscribe(topic.trim().getBytes(ZMQ.CHARSET));
                            }
                            logger.info("SUB socket connected to {} and subscribed to topics: {}", trimmedAddr, this.mySubTopics);
                        } else {
                            // Default legacy behaviour
                            sub.subscribe("".getBytes(ZMQ.CHARSET));
                           // logger.info("SUB socket connected and subscribed to all topics at address {}", trimmedAddr);
                        } 

                        subscribers.add(sub);
                       // logger.info("SUB socket connected and subscribed to address {}", trimmedAddr);
                    } catch (Exception e) {
                        logger.error("Failed to connect SUB socket to address '{}': {}", trimmedAddr, e.getMessage());
                    }
                }
            }
        } else {
            //logger.info("No ZMQ_SUB_CONNECT_ADDRESSES defined. This model is not subscribing to other models.");
        }

        // environment configuration (input reception)
        if (this.ASM_ENVIRONMENT_ADDRESS != null && !this.ASM_ENVIRONMENT_ADDRESS.isEmpty()) {
            try {
                ZMQ.Socket environmentSocket = context.createSocket(SocketType.SUB);
                environmentSocket.connect(this.ASM_ENVIRONMENT_ADDRESS);
                
                // Subscribe only to specific topics defined in the ASM_ENVIRONMENT_FUNCTIONS list
                if (this.ASM_ENVIRONMENT_FUNCTIONS != null) {
                    for (String topic : this.ASM_ENVIRONMENT_FUNCTIONS) {
                        if (topic != null && !topic.trim().isEmpty()) {
                            environmentSocket.subscribe(topic.trim().getBytes(ZMQ.CHARSET));
                        }
                    }

                }
                subscribers.add(environmentSocket);
                logger.info("Environment socket connected to address {}", this.ASM_ENVIRONMENT_ADDRESS);
            } catch (Exception e) {
                logger.error("Failed to connect to Environment at '{}': {}", this.ASM_ENVIRONMENT_ADDRESS, e.getMessage());
            }
        }
        
        logger.info("ZeroMQ Socket initialization completed with {} SUB connections.", subscribers.size());
    }
    }
 ///////////////////////////////////////////////////////////////////////////////////////////
    private void handleSubscriptionMessages() {
        boolean messageReceived = false;
        for (int i = 0; i < subscribers.size(); i++) {
            ZMQ.Socket sub = subscribers.get(i);
            String message;
            while ((message = sub.recvStr(ZMQ.DONTWAIT)) != null) {

                boolean topicReceived = false;
                for (String topic : this.ASM_ENVIRONMENT_FUNCTIONS) {
                    if (message.equals(topic)|| message.startsWith(topic + "(")) {
                        topicReceived = true;
                        break;
                    }
                }
                if (topicReceived) {
                    continue; // Skip processing the topic string itself as a JSON message
                }
                messageReceived = true;
                message = message.trim();
           //     logger.debug("Received message on SUB socket #{}: {}", i, message);
                try {
                    Map<String, String> receivedData = gson.fromJson(message, mapStringStringType);
                    if (receivedData != null) {
                        currentMonitoredValues.putAll(receivedData);

                        logger.trace("Monitored values updated: {}", currentMonitoredValues);
                    } else {
                        logger.warn("Parsed JSON was null from SUB socket #{}, msg='{}'", i, message);
                    }
                } catch (Exception e) {
                    logger.error("Failed to parse incoming JSON on SUB socket #{}: {}", i, e.getMessage());
                }
            }
        }
        if (!messageReceived) {
            logger.trace("No messages received on any SUB socket in this check.");
        }
    }

    private void handlePublisherMessages(RunOutput output) {
        Map<String, Object> response = new HashMap<>();
        response.putAll(output.getOutvalues());
        response.put("asm_status", output.getEsit().toString());
        String jsonResponse = gson.toJson(response);
        logger.info("[{}] Output: {}",this.sectionPrefix, jsonResponse);
        publisher.send(jsonResponse);
    }

    private void handleUnsafeState(Map<String, String> monitoredForStep) {
        logger.error("ASM state is UNSAFE after step with input: {}", monitoredForStep);
    }

    private void initializeStartingValues() {
        if (this.CONSOLE_INPUT_FUNCTIONS == null) {
            return;
        }
        for (int i = 0; i < this.CONSOLE_INPUT_FUNCTIONS.size(); i += 2) {
            String key = this.CONSOLE_INPUT_FUNCTIONS.get(i);
            String value = this.CONSOLE_INPUT_FUNCTIONS.get(i + 1);
            currentMonitoredValues.put(key, value);
            logger.info("Initialized starting value for key: {} with value: {}", key, value);
        }
        if (this.CONSOLE_INPUT_FUNCTIONS.size() % 2 != 0) {
            logger.warn("[{}] CONSOLE_INPUT_FUNCTIONS ha numero dispari di elementi, ultimo ignorato", sectionPrefix);
        }
        if (this.INITIAL_OUTPUTS != null && !this.INITIAL_OUTPUTS.isEmpty()) {
            this.currentMonitoredValues.putAll(this.INITIAL_OUTPUTS);
            logger.info("[{}] Seed INITIAL_OUTPUTS in currentMonitoredValues", this.sectionPrefix);
        }
    }
/////////////////////////////////////////////////////////////////////////////////////////////////////
    public void run() {
        if ("CHOREOGRAPHED".equals(this.executionMode)) {
            runAsChoreographed();
        } else if ("ORCHESTRATED".equals(this.executionMode)) {
            runAsOrchestrated();
        } else {
            runAsLegacyOrchestrated();
        }
    }
////////////////////////////////////////////////////////
    public void runAsChoreographed() {
        Properties global = SimulationLauncher.readConfig(properties.getProperty("composition_config"));
        ChoreographyPlan plan = ChoreographyPlan.from(new CompositionParser().parse(global.getProperty("setup.setup_comp")));
        StepInbox inbox = new StepInbox(plan.dependencies().get(sectionPrefix));
        EnvironmentSteps env = new EnvironmentSteps(SimulationLauncher.extractSection(global, "environment"));
        initializeStartingValues();
        currentMonitoredValues.putAll(INITIAL_OUTPUTS);
        try (ZContext context = new ZContext()) {
            ZMQ.Socket input = context.createSocket(SocketType.PULL);
            input.setReceiveTimeOut((int) Math.min(Integer.MAX_VALUE, 30000L + env.pauseMillis));
            input.bind(ChoreographyChannel.address(global, sectionPrefix));
            ChoreographyChannel output = new ChoreographyChannel(context, global, plan, sectionPrefix);
            Map<String,String> safeOutput = new HashMap<>(INITIAL_OUTPUTS);
            int step = 0;
            while (!inbox.finished()) {
                ChoreographyChannel.Frame frame = ChoreographyChannel.receive(input);
                if (frame.end()) inbox.end(frame.source(), frame.step());
                else inbox.receive(frame.source(), frame.step(), frame.data());
                while (inbox.ready() && !inbox.finished()) {
                    long startEpoch = eq2EpochNanos();
                    long start = System.nanoTime();
                    for (String payload : inbox.take()) updateMonitoredFromPayload(payload);
                    step++;
                    if (!hasAllRequiredInputs()) throw new IllegalStateException(sectionPrefix + " missing inputs at step " + step);
                    Map<String,String> monitored = new HashMap<>();
                    for (String key : requiredMonitored) {
                        currentMonitoredValues.forEach((location, value) -> {
                            if (location.equals(key) || location.startsWith(key + "(")) monitored.put(location, value);
                        });
                    }
                    long asmStart = System.nanoTime();
                    RunOutput result = sim.runStep(asmId, monitored);
                    logger.info("[{}] ASM step execution time: {} ms", sectionPrefix, (System.nanoTime() - asmStart) / 1e6);
                    if (result.getEsit() != Esit.SAFE) {
                        sim.rollback(asmId);
                        logger.warn("[{}] UNSAFE at step {}. Publishing previous safe output.", sectionPrefix, step);
                    } else {
                        safeOutput = new HashMap<>(result.getOutvalues());
                    }
                    output.publish(step, safeOutput, step == env.count());
                    long endEpochNs = eq2EpochNanos();
                    long duration = System.nanoTime() - start;
                    logger.info("[CHOREOGRAPHED] [{}] Step {}: {} ms", sectionPrefix, step, duration / 1e6);
                    logger.info("[EQ2_CHOR_STEP] model={} localStep={} startEpochNs={} endEpochNs={} durationNs={}",
                            sectionPrefix, step, startEpoch, endEpochNs, duration);
                }
            }
            if (step != env.count()) throw new IllegalStateException("Unexpected end after step " + step);
            output.end(step);
        }
    }

    //Helper for extracting data from JSON 
    private void updateMonitoredFromPayload(String payload) {
        try {
            Map<String, String> receivedData = gson.fromJson(payload, mapStringStringType);
            if (receivedData != null) {
                currentMonitoredValues.putAll(receivedData);
                logger.debug("[{}] monitored: {}", sectionPrefix, currentMonitoredValues);
            } else {
            }
        } catch (Exception e) {
            logger.error("[{}] Failed to parse JSON payload '{}': {}", sectionPrefix, payload, e.getMessage());
        }
    }
    
     //Backward-compatible: if ‘[’ and ‘]’ are omitted, it produces the same output as `String.split(separator)`.
     
    private static List<String> splitRespectingBrackets(String input, char separator) {
        List<String> tokens = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        int bracketDepth = 0;
        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);
            if (c == '[') {
                bracketDepth++;
                current.append(c);
            } else if (c == ']') {
                bracketDepth--;
                current.append(c);
            } else if (c == separator && bracketDepth == 0) {
                tokens.add(current.toString());
                current.setLength(0);
            } else {
                current.append(c);
            }
        }
        if (current.length() > 0 || !tokens.isEmpty()) {
            tokens.add(current.toString());
        }
        return tokens;
    }
    
    private void logStateTransition(Map<String, String> currentOutvalues) {
        List<String> changes = new ArrayList<>();
        
        for (Entry<String, String> entry : currentOutvalues.entrySet()) {
            String key = entry.getKey();
            Object newValue = entry.getValue();
            Object oldValue = previousOutvalues.get(key);
            
            if (oldValue == null) {

                changes.add(key + "=" + newValue);
            } else if (!oldValue.equals(newValue)) {

                changes.add(key + ": " + oldValue + " → " + newValue);
            }

        }
        
        if (!changes.isEmpty()) {
            logger.info("[{}] {}", sectionPrefix, String.join(", ", changes));
        }

    }

//////////////////////////////////////////////////////////////////////////////////////////////////////    
    public void runAsOrchestrated() {
        if (this.asmId <= 0) {
            logger.fatal("ASM ID was not initialized correctly. Aborting.");
            return;
        }

        try (ZContext context = new ZContext()) {
            ZMQ.Socket subSocket = context.createSocket(SocketType.SUB);
            ZMQ.Socket pubSocket = context.createSocket(SocketType.PUB);

            String orchPubAddr = "tcp://127.0.0.1:5550"; 
            String orchSubAddr = "tcp://127.0.0.1:5551"; 
           
            subSocket.connect(orchPubAddr);
            subSocket.subscribe(("CMD_" + this.sectionPrefix).getBytes(ZMQ.CHARSET));
            subSocket.subscribe("CMD:ROLLBACK_ALL".getBytes(ZMQ.CHARSET));
            subSocket.subscribe("CMD:STOP".getBytes(ZMQ.CHARSET));
            subSocket.subscribe("CMD:READY".getBytes(ZMQ.CHARSET)); 

            pubSocket.connect(orchSubAddr);

            logger.info("[{}] ORCHESTRATED Worker Started. Connected to the Master.", this.sectionPrefix);
            initializeStartingValues();

            if (this.INITIAL_OUTPUTS != null && !this.INITIAL_OUTPUTS.isEmpty()) {
                currentMonitoredValues.putAll(this.INITIAL_OUTPUTS);
                logger.info("[{}] Seed INITIAL_OUTPUTS in currentMonitoredValues: {} key",
                            this.sectionPrefix, this.INITIAL_OUTPUTS.size());
            }

   
            while (!Thread.currentThread().isInterrupted()) {
                String topic = subSocket.recvStr();
                String payload = subSocket.recvStr();
                if ("CMD:STOP".equals(topic)) return;
                if ("CMD:READY".equals(topic)) {
                    if (!INITIAL_OUTPUTS.isEmpty()) {
                        pubSocket.sendMore("BOOTSTRAP_" + sectionPrefix);
                        pubSocket.send(gson.toJson(INITIAL_OUTPUTS));
                    }
                    pubSocket.sendMore("READY_" + sectionPrefix);
                    pubSocket.send("READY");
                    continue;
                }
                if ("CMD:ROLLBACK_ALL".equals(topic)) {
                	if (this.lastStepWasSafe) 
                    logger.warn("[{}] ROLLBACK on the Orchestrator's command", this.sectionPrefix);
                    sim.rollback(this.asmId);
                    continue;
                }

                if (("CMD_" + this.sectionPrefix).equals(topic)) {
                    try {

                        Map<String, Object> command = gson.fromJson(payload, new TypeToken<Map<String, Object>>(){}.getType());
                        
                     if (command != null && "ROLLBACK".equals(command.get("cmd"))) {
                         if (this.lastStepWasSafe) {
                             sim.rollback(this.asmId);
                             logger.warn("[{}] Targeted ROLLBACK applied (back to last SAFE state).", this.sectionPrefix);
                         } else {
                             logger.warn("[{}] ROLLBACK skipped: already auto-reverted by AsmetaS.", this.sectionPrefix);
                         }
                         this.lastStepWasSafe = false;
                         continue;
                     }

                     Object dataObj = command.get("data");   // <-- resto invariato da qui                     
                        
                        
                        
                        if (dataObj instanceof List) {
                            for(Object item : (List<?>)dataObj) {
                                String jsonStr = String.valueOf(item);
                                if (jsonStr.startsWith("{")) updateMonitoredFromPayload(jsonStr);
                            }
                        }

                        if (hasAllRequiredInputs()) {
                            Map<String, String> monitoredForStep = new HashMap<>();

                            for (String baseKey : this.requiredMonitored) {
                                for (Map.Entry<String, String> entry : currentMonitoredValues.entrySet()) {
                                    if (entry.getKey().equals(baseKey) || entry.getKey().startsWith(baseKey + "(")) {
                                        monitoredForStep.put(entry.getKey(), entry.getValue());
                                    }
                                }
                            }

                            long asmStepStartNanos = System.nanoTime();

                            RunOutput output;

                            try {

                                output = sim.runStep(this.asmId, monitoredForStep);

                            } finally {

                                logger.info("[{}] ASM step execution time: {} ms", this.sectionPrefix, (System.nanoTime() - asmStepStartNanos) / 1_000_000.0);

                            }

                            Map<String, Object> response = new HashMap<>();
                            if (output.getEsit() == Esit.SAFE) {
                            	this.lastStepWasSafe = true;  
                                response.put("asm_status", "SAFE");
                                response.put("out_data", output.getOutvalues());
                                logger.info("[{}] Step COMPLETED (SAFE).", this.sectionPrefix);
                            } else {
                            	 this.lastStepWasSafe = false;  
                                response.put("asm_status", "UNSAFE");
                                handleUnsafeState(monitoredForStep);
                            }

                            pubSocket.sendMore("STATUS_" + this.sectionPrefix);
                            pubSocket.send(gson.toJson(response));
                            
                           //currentMonitoredValues.clear(); 
                        } 
                     else {
                        logMissingInputsIfAny();
                        Map<String, Object> response = new HashMap<>();
                        response.put("asm_status", "NOT_READY");
                        pubSocket.sendMore("STATUS_" + this.sectionPrefix);
                        pubSocket.send(gson.toJson(response));
                    }
                    } catch (Exception e) {
                        logger.error("[{}] Error during execution: {}", this.sectionPrefix, e.getMessage());
                    }
                }
            }
        } catch (Exception e) {
            logger.fatal("[{}] error in runAsOrchestrated: {}", this.sectionPrefix, e.getMessage(), e);
        }
    }
    //////////////////////////////////////////////
    public void runAsLegacyOrchestrated() {
        if (this.asmId <= 0) return;
        try {
            try (ZContext context = new ZContext()) {
                initializeZmqSockets(context);
                initializeStartingValues();

                while (!Thread.currentThread().isInterrupted()) {
                    boolean readyToStep = false;
                    if (this.isForkJoinMode) {
                        String topic = null, payload = null; 
                        for (ZMQ.Socket sub : subscribers) {
                            topic = sub.recvStr(ZMQ.DONTWAIT);
                            if (topic != null) { payload = sub.recvStr(); break; }
                        }
                        if (topic == null || payload == null) {
                            Thread.sleep(50);
                            continue;
                        }

                        if ("ORCH_CMD".equals(topic)) {
                            if ("CMD:ROLLBACK".equals(payload)) {
                                if (this.lastStepWasSafe) sim.rollback(asmId);
                                Map<String, String> statusMsg = new HashMap<>();
                                statusMsg.put("asm_status", "SAFE"); 
                                publisher.sendMore("STATUS_UPDATE");
                                publisher.send(gson.toJson(statusMsg));
                                continue;
                            } else if (payload.startsWith("DATA:")) {
                                Map<String, String> receivedData = gson.fromJson(payload.substring(5), mapStringStringType);
                                if (receivedData != null) currentMonitoredValues.putAll(receivedData);
                                readyToStep = true;
                            }
                        }
                    } else {
                        Thread.sleep(1000);
                        handleSubscriptionMessages();
                        if (hasAllRequiredInputs()) readyToStep = true;
                        else { logMissingInputsIfAny(); Thread.sleep(500); }
                    }

                    if (readyToStep) {
                    	Map<String, String> monitoredForStep = new HashMap<>();
                    	for (String baseKey : this.requiredMonitored) {
                    	    for (Map.Entry<String, String> entry : currentMonitoredValues.entrySet()) {
                    	        if (entry.getKey().equals(baseKey) || entry.getKey().startsWith(baseKey + "(")) {
                    	            monitoredForStep.put(entry.getKey(), entry.getValue());
                    	        }
                    	    }
                    	}
                        long asmStepStartNanos = System.nanoTime();
                        RunOutput output;
                        try {
                            output = sim.runStep(this.asmId, monitoredForStep);
                        } finally {
                            logger.info("[{}] ASM step execution time: {} ms", this.sectionPrefix, (System.nanoTime() - asmStepStartNanos) / 1_000_000.0);
                        }

                        if (this.isForkJoinMode) {
                            Map<String, Object> response = new HashMap<>(output.getOutvalues());
                            if (output.getEsit() == Esit.SAFE) {
                                this.lastStepWasSafe = true;
                                response.put("asm_status", "SAFE");
                            } else {
                                handleUnsafeState(monitoredForStep);                        
                                this.lastStepWasSafe = false;
                                response.put("asm_status", "UNSAFE");
                            }
                            String jsonResponse = gson.toJson(response);
                            publisher.sendMore("STATUS_UPDATE");
                            publisher.send(jsonResponse);
                            publisher.sendMore(this.sectionPrefix);
                            publisher.send(jsonResponse);
                        } else {
                            if (output.getEsit() == Esit.SAFE) handlePublisherMessages(output);
                            else { handleUnsafeState(monitoredForStep); handlePublisherMessages(output); }
                        }
                        this.currentMonitoredValues.clear();
                    }
                }
            }
        } catch (Exception e) {
            logger.fatal("CRITICAL ERROR in run loop: {}", e.getMessage(), e);
        }
    }    
    /////////////////////////////////////////////
    
    public void initializeSockets(ZContext context) {
        initializeZmqSockets(context);
        initializeStartingValues();
        if (this.CONSOLE_INPUT_FUNCTIONS != null) {
            logger.info("Starting values initialized: {}", currentMonitoredValues);
        } else {
            logger.info("No starting values provided.");
        }
    }

    public boolean runStep() throws Exception {
    	
    	if (this.isForkJoinMode) {
            logger.error("The runStep() method does not support ForkJoin mode. Use run() for continuous orchestration.");
            return false; 
        }
    	
        handleSubscriptionMessages();
   
        if (!hasAllRequiredInputs()) {
        	//Waiting for required inputs
            logMissingInputsIfAny();
            //currentMonitoredValues ​​does not yet contain all requiredMonitored values
            return false;
        }
        Map<String, String> monitoredForStep = new HashMap<>();
        for (String key : this.requiredMonitored) {
            monitoredForStep.put(key, currentMonitoredValues.get(key));
        }
        
        RunOutput output;
            long asmStepStartNanos = System.nanoTime();
            try {
                output = sim.runStep(this.asmId, monitoredForStep);
            } finally {
                logger.info("[{}] ASM step execution time: {} ms", this.sectionPrefix, (System.nanoTime() - asmStepStartNanos) / 1_000_000.0);
            }
                                                
            if (output.getEsit() == Esit.SAFE) {
                logger.info("ASM step SAFE. Output: {}", output.getOutvalues());
                handlePublisherMessages(output);
                this.currentMonitoredValues.clear();
                return true;
            } else {
                handleUnsafeState(monitoredForStep);
                handlePublisherMessages(output);
                this.currentMonitoredValues.clear();
                return false;
            }
    }

    ///////////////////////////////////////////////

    private boolean hasAllRequiredInputs() {
        if (requiredMonitored == null || requiredMonitored.isEmpty()) return true;

        for (String required : requiredMonitored) {
            if (currentMonitoredValues.containsKey(required)
                    && currentMonitoredValues.get(required) != null) continue;
            String prefix = required + "(";
            boolean foundParameterized = false;
            for (String key : currentMonitoredValues.keySet()) {
                if (key.startsWith(prefix) && key.endsWith(")")) {
                    String val = currentMonitoredValues.get(key);
                    
                    if (val != null) {
                        foundParameterized = true;
                        break;
                    }
                }
            }
            if (!foundParameterized) {
                logger.info("[{}] MISSING: {}", sectionPrefix, required);
                return false;
            }
        }
        return true;
    }

    private void logMissingInputsIfAny() {
        List<String> missing = new ArrayList<>();
        for (String baseKey : requiredMonitored) {
            boolean found = false;
            for (String currentKey : currentMonitoredValues.keySet()) {
                if (currentKey.equals(baseKey) || currentKey.startsWith(baseKey + "(")) {
                    found = true; break;
                }
            }
            if (!found) missing.add(baseKey);
        }
        if (!missing.isEmpty()) 
        	logger.warn("[{}] Waiting for required inputs: {}", sectionPrefix, missing);
    } 
}
