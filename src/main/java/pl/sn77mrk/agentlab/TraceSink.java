package pl.sn77mrk.agentlab;

import java.util.List;

import com.fasterxml.jackson.databind.node.ObjectNode;

/** Where finished traces go: a Langfuse server over HTTP, or memory in tests. Must never throw into the application. */
public interface TraceSink {
    void send(List<ObjectNode> events);
}
