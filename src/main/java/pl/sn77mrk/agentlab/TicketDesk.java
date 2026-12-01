package pl.sn77mrk.agentlab;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Two-phase ticket creation. The model can only <em>propose</em> a ticket (a tool); a human approves it through
 * {@link #approve}, which is not exposed as a tool, so no prompt can create a ticket on its own.
 */
public class TicketDesk {
    public enum Status { PENDING, CREATED }

    public record Ticket(String id, String summary, Status status) {}

    private final Map<String, Ticket> tickets = new LinkedHashMap<>();
    private int seq;

    public synchronized Ticket propose(String summary) {
        String id = "TCK-" + (++seq);
        Ticket t = new Ticket(id, summary, Status.PENDING);
        tickets.put(id, t);
        return t;
    }

    public synchronized Ticket approve(String id) {
        Ticket t = tickets.get(id);
        if (t == null) {
            throw new IllegalArgumentException("unknown ticket " + id);
        }
        Ticket created = new Ticket(t.id(), t.summary(), Status.CREATED);
        tickets.put(id, created);
        return created;
    }

    public synchronized List<Ticket> all() {
        return new ArrayList<>(tickets.values());
    }

    public synchronized long count(Status status) {
        return tickets.values().stream().filter(t -> t.status() == status).count();
    }
}
