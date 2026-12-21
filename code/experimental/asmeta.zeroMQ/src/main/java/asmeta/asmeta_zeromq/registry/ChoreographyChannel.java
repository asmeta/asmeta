package asmeta.asmeta_zeromq.registry;

import java.util.*;
import com.google.gson.Gson;
import org.zeromq.*;

/** One reliable queued connection per successor, including both branches of a fork. */
public final class ChoreographyChannel {
    private static final Gson JSON = new Gson();
    private final String source;
    private final Map<String,ZMQ.Socket> outputs = new LinkedHashMap<>();
    private final Set<String> current = new HashSet<>();

    public record Frame(String source, long step, String data, boolean end) {}

    public ChoreographyChannel(ZContext context, Properties config, ChoreographyPlan plan, String source) {
        this.source = source;
        plan.dependencies().forEach((target, dependencies) -> {
            if (dependencies.stream().noneMatch(d -> d.source.equals(source))) return;
            if (dependencies.stream().anyMatch(d -> d.source.equals(source) && d.delay == 0)) current.add(target);
            ZMQ.Socket push = context.createSocket(SocketType.PUSH);
            push.setImmediate(true);
            push.setSendTimeOut(30000);
            push.setLinger(3000);
            push.connect(address(config, target).replace("*", "127.0.0.1"));
            outputs.put(target, push);
        });
    }

    public static String address(Properties config, String model) {
        return Objects.requireNonNull(config.getProperty(model + ".ZMQ_PUB_SOCKET"), "Missing endpoint for " + model);
    }

    public void publish(long step, Map<String,String> data, boolean last) {
        send(new Frame(source, step, JSON.toJson(data), false), last);
    }

    public void end(long step) { send(new Frame(source, step, null, true), true); }

    private void send(Frame frame, boolean onlyCurrent) {
        String wire = JSON.toJson(frame);
        outputs.forEach((target, socket) -> {
            if ((!onlyCurrent || current.contains(target)) && !socket.send(wire))
                throw new IllegalStateException("Cannot deliver step " + frame.step() + " to " + target);
        });
    }

    public static Frame receive(ZMQ.Socket socket) {
        String wire = socket.recvStr();
        if (wire == null) throw new IllegalStateException("Timed out waiting for a choreography dependency");
        return JSON.fromJson(wire, Frame.class);
    }
}

