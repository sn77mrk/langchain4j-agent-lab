package pl.sn77mrk.agentlab;

import java.time.Instant;

import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.ToolExecutionResultMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.listener.ChatModelListener;
import dev.langchain4j.model.chat.listener.ChatModelRequestContext;
import dev.langchain4j.model.chat.listener.ChatModelResponseContext;

/** Turns every model call into a Langfuse "generation" through LangChain4j's {@link ChatModelListener} hook. */
public class TracingListener implements ChatModelListener {
    private static final String T0 = "agentlab.t0";
    private final Tracer tracer;

    public TracingListener(Tracer tracer) {
        this.tracer = tracer;
    }

    @Override
    public void onRequest(ChatModelRequestContext ctx) {
        ctx.attributes().put(T0, tracer.now());
    }

    @Override
    public void onResponse(ChatModelResponseContext ctx) {
        Instant end = tracer.now();
        Object t0 = ctx.attributes().get(T0);
        Instant start = t0 instanceof Instant i ? i : end;
        var messages = ctx.chatRequest().messages();
        String input = messages.isEmpty() ? "" : describe(messages.get(messages.size() - 1));
        AiMessage ai = ctx.chatResponse().aiMessage();
        String output = describe(ai);
        var usage = ctx.chatResponse().tokenUsage();
        int in = usage == null || usage.inputTokenCount() == null ? 0 : usage.inputTokenCount();
        int out = usage == null || usage.outputTokenCount() == null ? 0 : usage.outputTokenCount();
        tracer.generation(String.valueOf(ctx.chatResponse().modelName()), input, output, start, end, in, out);
    }

    static String describe(ChatMessage m) {
        if (m instanceof UserMessage u) {
            return u.singleText();
        }
        if (m instanceof ToolExecutionResultMessage t) {
            return "tool result (" + t.toolName() + "): " + t.text();
        }
        if (m instanceof AiMessage a) {
            if (a.hasToolExecutionRequests()) {
                StringBuilder sb = new StringBuilder("tool call:");
                a.toolExecutionRequests().forEach(r -> sb.append(' ').append(r.name()).append(r.arguments()));
                return sb.toString();
            }
            return a.text();
        }
        return String.valueOf(m);
    }
}
