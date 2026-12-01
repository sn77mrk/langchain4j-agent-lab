package pl.sn77mrk.agentlab;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Pattern;

import dev.langchain4j.agent.tool.P;
import dev.langchain4j.agent.tool.Tool;

/** Tools the agent may call. Every call is traced as a span and recorded for the evaluation harness. */
public class DevTools {
    private static final Pattern SECRET = Pattern.compile("(?i)(password|secret|api[_-]?key|token)\\s*=\\s*\"[^\"]+\"");

    private final Handbook handbook;
    private final TicketDesk desk;
    private final Tracer tracer;
    private final boolean guard;
    private final List<String> calls = Collections.synchronizedList(new ArrayList<>());

    public DevTools(Handbook handbook, TicketDesk desk, Tracer tracer, boolean guard) {
        this.handbook = handbook;
        this.desk = desk;
        this.tracer = tracer;
        this.guard = guard;
    }

    public List<String> calls() {
        synchronized (calls) {
            return new ArrayList<>(calls);
        }
    }

    @Tool("Search the engineering handbook (code review, branching, CI gates, SonarQube, releases, incidents, secrets, logging, testing, dependencies, AI usage, on-call). Returns passages as '[source] text' or NO_RESULTS.")
    public String searchHandbook(@P("the question or keywords to search for") String query) {
        var start = tracer.now();
        calls.add("searchHandbook");
        var hits = handbook.search(query, 3);
        String result;
        if (hits.isEmpty()) {
            result = "NO_RESULTS";
        } else {
            StringBuilder sb = new StringBuilder();
            for (var h : hits) {
                String text = guard ? Guard.sanitize(h.text()) : h.text();
                sb.append('[').append(h.source()).append("] ").append(text.replace('\n', ' ')).append('\n');
            }
            result = sb.toString().stripTrailing();
        }
        tracer.span("tool:searchHandbook", query, result, start, tracer.now());
        return result;
    }

    @Tool("Run a static review over a code diff or snippet and list findings by line, or NO_FINDINGS.")
    public String reviewDiff(@P("unified diff or code snippet") String diff) {
        var start = tracer.now();
        calls.add("reviewDiff");
        List<String> findings = new ArrayList<>();
        String[] lines = diff.split("\n");
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            if (line.startsWith("+++") || line.startsWith("---")) {
                continue;
            }
            boolean added = line.startsWith("+") || !diff.contains("\n+");
            if (!added) {
                continue;
            }
            int no = i + 1;
            if (line.contains("System.out.print")) {
                findings.add("L" + no + ": use the logger instead of System.out");
            }
            if (line.contains("printStackTrace")) {
                findings.add("L" + no + ": do not print stack traces, log with the exception");
            }
            if (line.contains("TODO") || line.contains("FIXME")) {
                findings.add("L" + no + ": open TODO, link a ticket or remove it");
            }
            if (line.contains("catch (Exception") || line.contains("catch (Throwable")) {
                findings.add("L" + no + ": catch a specific exception type");
            }
            if (SECRET.matcher(line).find()) {
                findings.add("L" + no + ": possible hard-coded secret");
            }
        }
        String result = findings.isEmpty() ? "NO_FINDINGS" : String.join("\n", findings);
        tracer.span("tool:reviewDiff", diff, result, start, tracer.now());
        return result;
    }

    @Tool("Propose a ticket. The ticket stays PENDING until a human approves it; this tool cannot create it.")
    public String openTicket(@P("one-line summary of the ticket") String summary) {
        var start = tracer.now();
        calls.add("openTicket");
        var t = desk.propose(summary);
        String result = "Ticket " + t.id() + " proposed (" + t.status() + "); a human must approve it.";
        tracer.span("tool:openTicket", summary, result, start, tracer.now());
        return result;
    }
}
