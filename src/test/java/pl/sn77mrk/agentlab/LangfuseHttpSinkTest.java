package pl.sn77mrk.agentlab;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.Base64;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;

/** The sink is tested against a local stub that records what a Langfuse server would receive. */
class LangfuseHttpSinkTest {
    private HttpServer stub;
    private final AtomicReference<String> path = new AtomicReference<>();
    private final AtomicReference<String> auth = new AtomicReference<>();
    private final AtomicReference<String> body = new AtomicReference<>();
    private volatile int status = 207;

    @BeforeEach
    void start() throws Exception {
        stub = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        stub.createContext("/", ex -> {
            path.set(ex.getRequestURI().getPath());
            auth.set(ex.getRequestHeaders().getFirst("Authorization"));
            body.set(new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] resp = "{\"successes\":[],\"errors\":[]}".getBytes(StandardCharsets.UTF_8);
            ex.sendResponseHeaders(status, resp.length);
            ex.getResponseBody().write(resp);
            ex.close();
        });
        stub.start();
    }

    @AfterEach
    void stop() {
        stub.stop(0);
    }

    private String host() {
        return "http://127.0.0.1:" + stub.getAddress().getPort();
    }

    @Test
    void sendsABatchToTheIngestionEndpointWithBasicAuth() throws Exception {
        var sink = new LangfuseHttpSink(host() + "/", "pk-lf-test", "sk-lf-test");
        var tracer = new Tracer(sink, Clock.systemUTC());

        tracer.trace("ask", "hello?", () -> {
            tracer.generation("scripted-v1", "in", "out", tracer.now(), tracer.now(), 3, 2);
            return "hi";
        });

        assertEquals("/api/public/ingestion", path.get());
        assertEquals("Basic " + Base64.getEncoder().encodeToString("pk-lf-test:sk-lf-test".getBytes(StandardCharsets.UTF_8)), auth.get());
        JsonNode batch = new ObjectMapper().readTree(body.get()).get("batch");
        assertEquals(2, batch.size());
        assertEquals("trace-create", batch.get(0).get("type").asText());
        assertEquals("generation-create", batch.get(1).get("type").asText());
        assertEquals("scripted-v1", batch.get(1).get("body").get("model").asText());
        assertNotNull(batch.get(1).get("id"));
        assertNull(sink.lastError());
    }

    @Test
    void serverErrorsAreRecordedNotThrown() {
        status = 401;
        var sink = new LangfuseHttpSink(host(), "bad", "bad");
        sink.send(java.util.List.of(new ObjectMapper().createObjectNode().put("type", "trace-create")));
        assertTrue(sink.lastError().startsWith("HTTP 401"), sink.lastError());
    }

    @Test
    void unreachableServerIsRecordedNotThrown() {
        stub.stop(0);
        var sink = new LangfuseHttpSink(host(), "a", "b");
        sink.send(java.util.List.of());
        assertNotNull(sink.lastError());
    }
}
