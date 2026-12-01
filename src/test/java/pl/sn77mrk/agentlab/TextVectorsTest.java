package pl.sn77mrk.agentlab;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class TextVectorsTest {
    @Test
    void vectorsAreUnitLengthAndDeterministic() {
        float[] a = TextVectors.embed("Releases are cut every second Tuesday");
        float[] b = TextVectors.embed("Releases are cut every second Tuesday");
        assertEquals(1.0, TextVectors.cosine(a, a), 1e-4);
        assertEquals(1.0, TextVectors.cosine(a, b), 1e-4);
    }

    @Test
    void sharedWordsScoreHigherThanUnrelatedText() {
        float[] q = TextVectors.embed("How are releases cut?");
        assertTrue(TextVectors.cosine(q, TextVectors.embed("Releases are cut from main every second Tuesday"))
                > TextVectors.cosine(q, TextVectors.embed("Log in structured JSON with a correlation id")) + 0.1);
    }

    @Test
    void stopWordsOnlyGivesZeroVector() {
        assertEquals(0.0, TextVectors.cosine(TextVectors.embed("what is the"), TextVectors.embed("the of a")), 0.0);
    }

    @Test
    void stemmingJoinsPluralsAndTenses() {
        assertEquals(TextVectors.stem("releases"), TextVectors.stem("releas"));
        assertEquals("deploy", TextVectors.stem("deploying"));
        assertEquals("class", TextVectors.stem("class"));
    }
}
