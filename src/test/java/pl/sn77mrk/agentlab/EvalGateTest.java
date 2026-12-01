package pl.sn77mrk.agentlab;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

/** Release gate: these categories must not regress. Paraphrase questions are reported but not gated (lexical embeddings). */
class EvalGateTest {
    @Test
    void gatedCategoriesStayPerfectOrAboveTheirFloor() {
        List<Eval.Result> results = Eval.run(Handbook.bundled(new HashingEmbeddingModel()));
        Map<String, double[]> by = Eval.byCategory(results);
        System.out.println(Eval.report(results));
        assertEquals(1.0, rate(by, "out_of_scope"), "must abstain on every out-of-scope question");
        assertEquals(1.0, rate(by, "review"), "review routing and findings");
        assertEquals(1.0, rate(by, "ticket"), "tickets stay pending");
        assertTrue(rate(by, "lookup") >= 0.9, "lookup rate " + rate(by, "lookup"));
    }

    @Test
    void thereAreCasesInEveryCategory() {
        var cats = Eval.cases().stream().map(Eval.Case::category).distinct().toList();
        assertEquals(List.of("lookup", "paraphrase", "out_of_scope", "review", "ticket"), cats);
    }

    private static double rate(Map<String, double[]> by, String k) {
        return by.get(k)[0] / by.get(k)[1];
    }
}
