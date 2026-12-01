package pl.sn77mrk.agentlab;

import java.util.Locale;
import java.util.Set;

/**
 * Deterministic bag-of-words embedder (hashing trick, signed buckets, unigrams + bigrams, stop-words removed).
 * It is not a semantic model: it matches shared words, which is enough to exercise the RAG plumbing offline.
 */
public final class TextVectors {
    public static final int DIM = 4096;
    private static final Set<String> STOP = Set.of("a", "an", "the", "is", "are", "of", "to", "in", "on", "and", "or", "for", "do", "does",
            "what", "how", "we", "our", "my", "i", "you", "it", "be", "by", "at", "with", "that", "this", "can", "should", "must", "any", "as");

    private TextVectors() {}

    public static float[] embed(String text) {
        float[] v = new float[DIM];
        String prev = null;
        for (String raw : text.toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{Nd}]+")) {
            if (raw.isEmpty() || STOP.contains(raw)) {
                continue;
            }
            String t = stem(raw);
            add(v, t, 1.0f);
            if (prev != null) {
                add(v, prev + " " + t, 0.5f);
            }
            prev = t;
        }
        double norm = 0;
        for (float x : v) {
            norm += (double) x * x;
        }
        if (norm > 0) {
            float inv = (float) (1.0 / Math.sqrt(norm));
            for (int i = 0; i < DIM; i++) {
                v[i] *= inv;
            }
        }
        return v;
    }

    public static double cosine(float[] a, float[] b) {
        double s = 0;
        for (int i = 0; i < a.length; i++) {
            s += (double) a[i] * b[i];
        }
        return s;
    }

    static String stem(String w) {
        if (w.length() > 4 && w.endsWith("ies")) {
            return w.substring(0, w.length() - 3) + "y";
        }
        if (w.length() > 4 && w.endsWith("ing")) {
            return w.substring(0, w.length() - 3);
        }
        if (w.length() > 3 && w.endsWith("es")) {
            return w.substring(0, w.length() - 2);
        }
        if (w.length() > 3 && w.endsWith("s") && !w.endsWith("ss")) {
            return w.substring(0, w.length() - 1);
        }
        if (w.length() > 3 && w.endsWith("ed")) {
            return w.substring(0, w.length() - 2);
        }
        return w;
    }

    private static void add(float[] v, String token, float weight) {
        int h = token.hashCode() * 0x9E3779B1;
        h ^= (h >>> 15);
        int idx = Math.floorMod(h, DIM);
        float sign = ((h >>> 7) & 1) == 0 ? 1f : -1f;
        v[idx] += sign * weight;
    }
}
