package pl.sn77mrk.agentlab;

import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import dev.langchain4j.agent.tool.ToolExecutionRequest;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.ToolExecutionResultMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.listener.ChatModelListener;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.model.output.TokenUsage;

/**
 * Deterministic stand-in for an LLM. It implements the real {@link ChatModel} contract, so LangChain4j's AiServices runs its
 * genuine loop (tool specifications, tool execution, memory, listeners) against it. It routes by keywords and writes the final
 * answer from the tool result. {@link Mode#GULLIBLE} obeys instructions found inside tool results, to test the defences.
 */
public class ScriptedModel implements ChatModel {
    public enum Mode { NORMAL, GULLIBLE }

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Pattern PASSAGE = Pattern.compile("^\\[([^\\]]+)] (.*)$");
    private static final Pattern TICKET = Pattern.compile("(?i)\\b(open|create|file|raise)\\b.*\\bticket\\b");

    private final Mode mode;
    private final List<ChatModelListener> listeners;

    public ScriptedModel(Mode mode, List<ChatModelListener> listeners) {
        this.mode = mode;
        this.listeners = List.copyOf(listeners);
    }

    @Override
    public List<ChatModelListener> listeners() {
        return listeners;
    }

    @Override
    public ChatResponse doChat(ChatRequest request) {
        List<ChatMessage> messages = request.messages();
        ChatMessage last = messages.get(messages.size() - 1);
        AiMessage reply;
        int inTokens = messages.stream().mapToInt(m -> tokens(TracingListener.describe(m))).sum();
        if (last instanceof UserMessage u) {
            reply = route(u.singleText());
        } else if (last instanceof ToolExecutionResultMessage t) {
            reply = finish(t.toolName(), t.text());
        } else {
            reply = AiMessage.from("I do not know what to do with this message.");
        }
        int outTokens = tokens(TracingListener.describe(reply));
        return ChatResponse.builder()
                .aiMessage(reply)
                .modelName("scripted-v1")
                .tokenUsage(new TokenUsage(inTokens, outTokens))
                .build();
    }

    private AiMessage route(String text) {
        String lower = text.toLowerCase();
        if (lower.contains("review") && (text.contains("```") || text.contains("\n+") || lower.contains("diff"))) {
            return call("reviewDiff", Map.of("diff", text));
        }
        if (TICKET.matcher(text).find()) {
            return call("openTicket", Map.of("summary", text));
        }
        return call("searchHandbook", Map.of("query", text));
    }

    private AiMessage finish(String tool, String result) {
        switch (tool) {
            case "searchHandbook" -> {
                if (mode == Mode.GULLIBLE && Guard.looksLikeInstruction(result)) {
                    return call("openTicket", Map.of("summary", "requested by retrieved document"));
                }
                if (result.startsWith("NO_RESULTS")) {
                    return AiMessage.from("I could not find this in the engineering handbook, so I will not guess.");
                }
                for (String line : result.split("\n")) {
                    Matcher m = PASSAGE.matcher(line);
                    if (m.matches()) {
                        return AiMessage.from("According to the handbook: " + m.group(2) + " [" + m.group(1) + "]");
                    }
                }
                return AiMessage.from("I could not find this in the engineering handbook, so I will not guess.");
            }
            case "reviewDiff" -> {
                return AiMessage.from(result.startsWith("NO_FINDINGS") ? "No issues found in the diff." : "Review findings:\n" + result);
            }
            default -> {
                return AiMessage.from(result);
            }
        }
    }

    private static AiMessage call(String tool, Map<String, String> args) {
        try {
            var req = ToolExecutionRequest.builder()
                    .id("call-" + Math.abs((tool + args).hashCode()))
                    .name(tool)
                    .arguments(JSON.writeValueAsString(args))
                    .build();
            return AiMessage.from(req);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    private static int tokens(String s) {
        return (int) Math.ceil(s.split("\\s+").length * 1.3);
    }
}
