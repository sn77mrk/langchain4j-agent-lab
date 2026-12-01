package pl.sn77mrk.agentlab;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

/**
 * Builds Langfuse-style ingestion events (trace-create, generation-create, span-create) for one request and sends
 * them as one batch when the request ends. The envelope follows Langfuse's public ingestion API; it is verified here
 * only against a local stub server, not against a live Langfuse instance.
 */
public class Tracer {
    private static final ObjectMapper JSON = new ObjectMapper();

    private static final class Active {
        final String traceId = UUID.randomUUID().toString();
        final List<ObjectNode> events = new ArrayList<>();
    }

    private final TraceSink sink;
    private final Clock clock;
    private final ThreadLocal<Active> current = new ThreadLocal<>();

    public Tracer(TraceSink sink, Clock clock) {
        this.sink = sink;
        this.clock = clock;
    }

    public Instant now() {
        return clock.instant();
    }

    /** Runs {@code body} as one trace; model calls and tool calls made on this thread become children of it. */
    public String trace(String name, String input, Supplier<String> body) {
        Active a = new Active();
        current.set(a);
        Instant start = clock.instant();
        String output = null;
        String error = null;
        try {
            output = body.get();
            return output;
        } catch (RuntimeException e) {
            error = e.getClass().getSimpleName() + ": " + e.getMessage();
            throw e;
        } finally {
            ObjectNode b = JSON.createObjectNode();
            b.put("id", a.traceId);
            b.put("name", name);
            b.put("timestamp", start.toString());
            b.put("input", input);
            if (output != null) {
                b.put("output", output);
            }
            if (error != null) {
                b.put("metadata", error);
            }
            a.events.add(0, envelope("trace-create", start, b));
            current.remove();
            try {
                sink.send(a.events);
            } catch (RuntimeException ignored) {
                // observability must not break the request
            }
        }
    }

    public void generation(String model, String input, String output, Instant start, Instant end, int inTokens, int outTokens) {
        Active a = current.get();
        if (a == null) {
            return;
        }
        ObjectNode b = JSON.createObjectNode();
        b.put("id", UUID.randomUUID().toString());
        b.put("traceId", a.traceId);
        b.put("name", "chat");
        b.put("model", model);
        b.put("input", input);
        b.put("output", output);
        b.put("startTime", start.toString());
        b.put("endTime", end.toString());
        ObjectNode usage = b.putObject("usage");
        usage.put("input", inTokens);
        usage.put("output", outTokens);
        usage.put("unit", "TOKENS");
        a.events.add(envelope("generation-create", start, b));
    }

    public void span(String name, String input, String output, Instant start, Instant end) {
        Active a = current.get();
        if (a == null) {
            return;
        }
        ObjectNode b = JSON.createObjectNode();
        b.put("id", UUID.randomUUID().toString());
        b.put("traceId", a.traceId);
        b.put("name", name);
        b.put("input", input);
        b.put("output", output);
        b.put("startTime", start.toString());
        b.put("endTime", end.toString());
        a.events.add(envelope("span-create", start, b));
    }

    private static ObjectNode envelope(String type, Instant ts, ObjectNode body) {
        ObjectNode e = JSON.createObjectNode();
        e.put("id", UUID.randomUUID().toString());
        e.put("type", type);
        e.put("timestamp", ts.toString());
        e.set("body", body);
        return e;
    }
}
