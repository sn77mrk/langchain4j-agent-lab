package pl.sn77mrk.agentlab;

import java.util.ArrayList;
import java.util.List;

import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.model.output.Response;

/** LangChain4j {@link EmbeddingModel} backed by {@link TextVectors}: deterministic, offline, no API key. */
public class HashingEmbeddingModel implements EmbeddingModel {

    @Override
    public Response<List<Embedding>> embedAll(List<TextSegment> segments) {
        List<Embedding> out = new ArrayList<>(segments.size());
        for (TextSegment s : segments) {
            out.add(Embedding.from(TextVectors.embed(s.text())));
        }
        return Response.from(out);
    }

    @Override
    public int dimension() {
        return TextVectors.DIM;
    }
}
