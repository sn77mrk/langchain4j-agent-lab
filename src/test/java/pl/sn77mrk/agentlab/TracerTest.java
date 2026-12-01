package pl.sn77mrk.agentlab;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.fasterxml.jackson.databind.node.ObjectNode;

class TracerTest {
    private static final Instant T0 = Instant.parse("2026-12-02T09:00:00Z");
    private final Clock clock = Clock.fixed(T0, ZoneOffset.UTC);

    @Test
    @SuppressWarnings("unchecked")
    void oneBatchPerTraceWithTraceFirstAndChildrenLinkedToIt() {
        TraceSink sink = mock(TraceSink.class);
        var tracer = new Tracer(sink, clock);

        String out = tracer.trace("ask", "q?", () -> {
            tracer.generation("m", "in", "tool call", T0, T0.plusMillis(5), 10, 4);
            tracer.span("tool:x", "a", "b", T0, T0.plusMillis(1));
            tracer.generation("m", "tool result", "answer", T0, T0.plusMillis(7), 12, 6);
            return "answer";
        });

        assertEquals("answer", out);
        ArgumentCaptor<List<ObjectNode>> cap = ArgumentCaptor.forClass(List.class);
        verify(sink, times(1)).send(cap.capture());
        List<ObjectNode> events = cap.getValue();
        assertEquals(List.of("trace-create", "generation-create", "span-create", "generation-create"),
                events.stream().map(e -> e.get("type").asText()).toList());
        String traceId = events.get(0).get("body").get("id").asText();
        assertEquals("answer", events.get(0).get("body").get("output").asText());
        for (ObjectNode e : events.subList(1, events.size())) {
            assertEquals(traceId, e.get("body").get("traceId").asText());
        }
        assertEquals(12, events.get(3).get("body").get("usage").get("input").asInt());
        assertEquals("TOKENS", events.get(3).get("body").get("usage").get("unit").asText());
    }

    @Test
    @SuppressWarnings("unchecked")
    void failureIsRecordedAndRethrown() {
        TraceSink sink = mock(TraceSink.class);
        var tracer = new Tracer(sink, clock);
        assertThrows(IllegalStateException.class, () -> tracer.trace("ask", "q", () -> {
            throw new IllegalStateException("boom");
        }));
        ArgumentCaptor<List<ObjectNode>> cap = ArgumentCaptor.forClass(List.class);
        verify(sink).send(cap.capture());
        assertEquals("IllegalStateException: boom", cap.getValue().get(0).get("body").get("metadata").asText());
    }

    @Test
    void aBrokenSinkDoesNotBreakTheRequest() {
        TraceSink sink = mock(TraceSink.class);
        doThrow(new IllegalStateException("down")).when(sink).send(anyList());
        assertEquals("ok", new Tracer(sink, clock).trace("ask", "q", () -> "ok"));
    }

    @Test
    void eventsOutsideATraceAreIgnored() {
        TraceSink sink = mock(TraceSink.class);
        new Tracer(sink, clock).span("x", "a", "b", T0, T0);
        org.mockito.Mockito.verifyNoInteractions(sink);
    }
}
