package pl.sn77mrk.agentlab;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

/** POSTs a batch to {@code <host>/api/public/ingestion} with HTTP Basic auth (public key : secret key). */
public class LangfuseHttpSink implements TraceSink {
    private static final ObjectMapper JSON = new ObjectMapper();

    private final URI endpoint;
    private final String authHeader;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
    private final AtomicReference<String> lastError = new AtomicReference<>();

    public LangfuseHttpSink(String host, String publicKey, String secretKey) {
        String base = host.endsWith("/") ? host.substring(0, host.length() - 1) : host;
        this.endpoint = URI.create(base + "/api/public/ingestion");
        this.authHeader = "Basic " + Base64.getEncoder().encodeToString((publicKey + ":" + secretKey).getBytes(StandardCharsets.UTF_8));
    }

    @Override
    public void send(List<ObjectNode> events) {
        try {
            ObjectNode body = JSON.createObjectNode();
            body.putArray("batch").addAll(events);
            HttpRequest req = HttpRequest.newBuilder(endpoint)
                    .timeout(Duration.ofSeconds(5))
                    .header("Content-Type", "application/json")
                    .header("Authorization", authHeader)
                    .POST(HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(body)))
                    .build();
            HttpResponse<String> r = http.send(req, HttpResponse.BodyHandlers.ofString());
            if (r.statusCode() >= 300) {
                lastError.set("HTTP " + r.statusCode() + ": " + r.body());
            } else {
                lastError.set(null);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            lastError.set("interrupted");
        } catch (Exception e) {
            lastError.set(e.getClass().getSimpleName() + ": " + e.getMessage());
        }
    }

    /** Last delivery problem, or null when the last batch was accepted. */
    public String lastError() {
        return lastError.get();
    }
}
