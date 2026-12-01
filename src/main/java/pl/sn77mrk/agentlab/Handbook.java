package pl.sn77mrk.agentlab;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import dev.langchain4j.data.document.Document;
import dev.langchain4j.data.document.Metadata;
import dev.langchain4j.data.document.splitter.DocumentSplitters;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.store.embedding.EmbeddingMatch;
import dev.langchain4j.store.embedding.EmbeddingSearchRequest;
import dev.langchain4j.store.embedding.inmemory.InMemoryEmbeddingStore;

/** The RAG part: documents are split, embedded and stored; search returns passages above a relevance floor. */
public class Handbook {
    /** Cosine-similarity floor below which nothing is returned (calibrated on out-of-scope questions, see README). */
    public static final double MIN_COSINE = 0.15;

    public static final List<String> BUNDLED = List.of("code-review", "branching", "ci-gates", "sonar-quality-gate", "releases",
            "incidents", "secrets", "logging", "testing", "dependencies", "ai-usage", "on-call");

    public record Hit(String source, String text, double cosine) {}

    private final EmbeddingModel model;
    private final InMemoryEmbeddingStore<TextSegment> store = new InMemoryEmbeddingStore<>();

    public Handbook(EmbeddingModel model, List<Document> documents) {
        this.model = model;
        var splitter = DocumentSplitters.recursive(300, 30);
        List<TextSegment> segments = new ArrayList<>();
        for (Document d : documents) {
            segments.addAll(splitter.split(d));
        }
        List<Embedding> embeddings = model.embedAll(segments).content();
        store.addAll(embeddings, segments);
    }

    public static Document document(String source, String text) {
        return Document.from(text, Metadata.from("source", source));
    }

    public static List<Document> bundled() {
        List<Document> docs = new ArrayList<>();
        for (String id : BUNDLED) {
            try (InputStream in = Handbook.class.getResourceAsStream("/handbook/" + id + ".md")) {
                if (in == null) {
                    throw new IllegalStateException("missing resource for " + id);
                }
                docs.add(document(id, new String(in.readAllBytes(), StandardCharsets.UTF_8).strip()));
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
        return docs;
    }

    public static Handbook bundled(EmbeddingModel model) {
        return new Handbook(model, bundled());
    }

    public List<Hit> search(String query, int maxResults) {
        Embedding q = model.embed(query).content();
        var request = EmbeddingSearchRequest.builder().queryEmbedding(q).maxResults(maxResults).build();
        List<Hit> hits = new ArrayList<>();
        for (EmbeddingMatch<TextSegment> m : store.search(request).matches()) {
            double cosine = 2 * m.score() - 1; // the in-memory store reports (cosine + 1) / 2
            if (cosine >= MIN_COSINE) {
                hits.add(new Hit(m.embedded().metadata().getString("source"), m.embedded().text(), cosine));
            }
        }
        return hits;
    }
}
