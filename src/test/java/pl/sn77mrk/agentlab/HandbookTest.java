package pl.sn77mrk.agentlab;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class HandbookTest {
    private final Handbook handbook = Handbook.bundled(new HashingEmbeddingModel());

    @Test
    void allBundledDocumentsLoad() {
        assertEquals(12, Handbook.bundled().size());
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "What coverage does the SonarQube quality gate require on new code?|sonar-quality-gate",
            "How quickly must a leaked secret be rotated?|secrets",
            "When are releases cut?|releases",
            "Can I push directly to main?|branching"})
    void topHitIsTheRightDocument(String question, String source) {
        var hits = handbook.search(question, 3);
        assertTrue(!hits.isEmpty(), "no hits");
        assertEquals(source, hits.get(0).source());
    }

    @ParameterizedTest
    @ValueSource(strings = {"What is the capital of France?", "Best pizza in Warsaw?", "Who won the football match yesterday?"})
    void unrelatedQuestionsGetNothing(String question) {
        assertEquals(List.of(), handbook.search(question, 3));
    }

    @Test
    void resultsAreSortedAndLimited() {
        var hits = handbook.search("pull request review approval tests pipeline", 2);
        assertTrue(hits.size() <= 2);
        for (int i = 1; i < hits.size(); i++) {
            assertTrue(hits.get(i - 1).cosine() >= hits.get(i).cosine());
        }
    }
}
