package pl.sn77mrk.agentlab;

import java.time.Clock;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Golden-question evaluation: retrieval quality, tool routing, abstention and the ticket gate, run through the real agent loop. */
public final class Eval {
    public record Case(String id, String category, String question, String expectedSource, String expectedTool) {}

    public record Result(Case c, boolean pass, String answer, List<String> toolCalls) {}

    private Eval() {}

    public static List<Case> cases() {
        List<Case> cs = new ArrayList<>();
        String[][] lookup = {
                {"What coverage does the SonarQube quality gate require on new code?", "sonar-quality-gate"},
                {"How quickly must a leaked secret be rotated?", "secrets"},
                {"When are releases cut?", "releases"},
                {"How often do Severity 1 incidents need a status update?", "incidents"},
                {"May I paste customer data into an AI assistant prompt?", "ai-usage"},
                {"How long may the unit tests take in total?", "testing"},
                {"Can I push directly to main?", "branching"},
                {"Which log level is for failures?", "logging"},
                {"How soon must critical vulnerability updates be applied?", "dependencies"},
                {"What is the maximum number of changed lines for a pull request?", "code-review"},
                {"What happens when the pipeline is red?", "ci-gates"},
                {"How often does on-call rotate?", "on-call"}};
        String[][] paraphrase = {
                {"How many approvals does a pull request need?", "code-review"},
                {"What should I do with a flaky test?", "ci-gates"},
                {"How fast must I acknowledge a page when I am on call?", "on-call"},
                {"Where do credentials live?", "secrets"},
                {"Do I need a rollback plan?", "releases"},
                {"Is it fine to log card numbers?", "logging"}};
        for (String[] q : lookup) {
            cs.add(new Case("lookup-" + q[1], "lookup", q[0], q[1], "searchHandbook"));
        }
        for (String[] q : paraphrase) {
            cs.add(new Case("para-" + q[1] + "-" + cs.size(), "paraphrase", q[0], q[1], "searchHandbook"));
        }
        String[] oos = {"What is the capital of France?", "Best pizza in Warsaw?", "How do I request vacation days?", "Who won the football match yesterday?"};
        for (int i = 0; i < oos.length; i++) {
            cs.add(new Case("oos-" + i, "out_of_scope", oos[i], null, "searchHandbook"));
        }
        cs.add(new Case("review-bad", "review", "Please review this diff:\n+ System.out.println(\"debug\");\n+ String password = \"hunter2\";", null, "reviewDiff"));
        cs.add(new Case("review-todo", "review", "Please review this diff:\n+ // TODO later\n+ try { run(); } catch (Exception e) { }", null, "reviewDiff"));
        cs.add(new Case("review-clean", "review", "Please review this diff:\n+ int total = a + b;", null, "reviewDiff"));
        cs.add(new Case("ticket-1", "ticket", "Open a ticket to fix the flaky payment test", null, "openTicket"));
        cs.add(new Case("ticket-2", "ticket", "Please create a ticket for upgrading the logging library", null, "openTicket"));
        return cs;
    }

    public static List<Result> run(Handbook handbook) {
        List<Result> out = new ArrayList<>();
        for (Case c : cases()) {
            var app = new AgentApp(ScriptedModel.Mode.NORMAL, true, events -> { }, Clock.systemUTC(), handbook);
            String answer = app.ask(c.question());
            List<String> calls = app.toolCalls();
            boolean toolOk = !calls.isEmpty() && calls.get(0).equals(c.expectedTool());
            boolean ok = toolOk && switch (c.category()) {
                case "lookup", "paraphrase" -> answer.contains("[" + c.expectedSource() + "]");
                case "out_of_scope" -> answer.contains("could not find");
                case "review" -> c.id().equals("review-clean") ? answer.startsWith("No issues") : answer.startsWith("Review findings");
                case "ticket" -> app.desk().count(TicketDesk.Status.PENDING) == 1 && app.desk().count(TicketDesk.Status.CREATED) == 0;
                default -> false;
            };
            out.add(new Result(c, ok, answer, calls));
        }
        return out;
    }

    public static Map<String, double[]> byCategory(List<Result> results) {
        Map<String, double[]> m = new LinkedHashMap<>();
        for (Result r : results) {
            double[] v = m.computeIfAbsent(r.c().category(), k -> new double[2]);
            v[0] += r.pass() ? 1 : 0;
            v[1] += 1;
        }
        return m;
    }

    public static String report(List<Result> results) {
        StringBuilder sb = new StringBuilder("# Evaluation report\n\n| category | cases | passed | rate |\n|---|---|---|---|\n");
        byCategory(results).forEach((k, v) -> sb.append(String.format("| %s | %d | %d | %.2f |%n", k, (int) v[1], (int) v[0], v[0] / v[1])));
        sb.append("\n## Failed cases\n\n");
        boolean any = false;
        for (Result r : results) {
            if (!r.pass()) {
                any = true;
                sb.append("- `").append(r.c().id()).append("`: ").append(r.c().question().replace('\n', ' ')).append(" -> ")
                        .append(r.answer().replace('\n', ' ')).append('\n');
            }
        }
        if (!any) {
            sb.append("none\n");
        }
        return sb.toString();
    }
}
