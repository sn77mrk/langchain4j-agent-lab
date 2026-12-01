package pl.sn77mrk.agentlab;

/** The AiServices contract: one method, the framework builds the implementation. */
public interface Assistant {
    String chat(String userMessage);
}
