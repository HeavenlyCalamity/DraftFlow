package com.draftflow.rag;

import org.springframework.ai.document.Document;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class PgVectorRagService implements RagService {

    private static final String CATEGORY_COVERED_TOPIC = "covered_topic";

    private final VectorStore vectorStore;
    private final TokenTextSplitter textSplitter;

    public PgVectorRagService(VectorStore vectorStore, TokenTextSplitter textSplitter) {
        this.vectorStore = vectorStore;
        this.textSplitter = textSplitter;
    }

    @Override
    public int ingest(KnowledgeDocumentRequest request) {
        if (request == null || request.content() == null || request.content().isBlank()) {
            return 0;
        }
        Map<String, Object> baseMeta = new HashMap<>();
        if (request.metadata() != null) {
            baseMeta.putAll(request.metadata());
        }
        if (request.title() != null && !request.title().isBlank()) {
            baseMeta.put("title", request.title());
        }
        if (request.category() != null && !request.category().isBlank()) {
            baseMeta.put("category", request.category());
        }
        if (request.sourceUrl() != null && !request.sourceUrl().isBlank()) {
            baseMeta.put("sourceUrl", request.sourceUrl());
        }
        baseMeta.put("ingestedAt", Instant.now().toString());

        Document sourceDoc = new Document(request.content(), baseMeta);
        List<Document> splitDocs = textSplitter.split(List.of(sourceDoc));
        if (splitDocs.isEmpty()) {
            return 0;
        }

        List<Document> enriched = new ArrayList<>(splitDocs.size());
        for (int i = 0; i < splitDocs.size(); i++) {
            Document chunk = splitDocs.get(i);
            Map<String, Object> chunkMeta = new HashMap<>(chunk.getMetadata());
            chunkMeta.put("chunkIndex", i);
            chunkMeta.put("totalChunks", splitDocs.size());
            enriched.add(new Document(chunk.getText(), chunkMeta));
        }

        vectorStore.add(enriched);
        return enriched.size();
    }

    @Override
    public List<KnowledgeMatch> search(String query, int topK, String category) {
        if (query == null || query.isBlank()) {
            return List.of();
        }
        SearchRequest.Builder builder = SearchRequest.builder()
                .query(query)
                .topK(Math.max(1, topK));
        if (category != null && !category.isBlank()) {
            builder.filterExpression("category == '" + sanitizeFilterValue(category) + "'");
        }
        List<Document> docs = vectorStore.similaritySearch(builder.build());
        if (docs == null) {
            return List.of();
        }
        return docs.stream()
                .map(doc -> new KnowledgeMatch(doc.getId(), doc.getText(), doc.getMetadata(), doc.getScore()))
                .toList();
    }

    @Override
    public String formatContext(String query, int topK, String category) {
        List<KnowledgeMatch> matches = search(query, topK, category);
        if (matches.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < matches.size(); i++) {
            KnowledgeMatch m = matches.get(i);
            Object title = m.metadata() != null ? m.metadata().getOrDefault("title", "Reference") : "Reference";
            sb.append('[').append(i + 1).append("] ").append(title).append(":\n")
                    .append(m.content()).append("\n\n");
        }
        return sb.toString().trim();
    }

    @Override
    public boolean isTopicRecentlyCovered(String topicPrompt, double similarityThreshold) {
        if (topicPrompt == null || topicPrompt.isBlank()) {
            return false;
        }
        SearchRequest request = SearchRequest.builder()
                .query(topicPrompt)
                .topK(1)
                .similarityThreshold(similarityThreshold)
                .filterExpression("category == '" + CATEGORY_COVERED_TOPIC + "'")
                .build();
        List<Document> hits = vectorStore.similaritySearch(request);
        return hits != null && !hits.isEmpty();
    }

    @Override
    public void recordCoveredTopic(String pipelineRunId, String title, String summary, String niche) {
        String text = (title != null ? title : "") + "\n" + (summary != null ? summary : "");
        if (text.isBlank()) {
            return;
        }
        ingest(new KnowledgeDocumentRequest(
                title,
                text.trim(),
                CATEGORY_COVERED_TOPIC,
                null,
                Map.of("pipelineRunId", pipelineRunId, "niche", niche != null ? niche : "")
        ));
    }

    private String sanitizeFilterValue(String value) {
        return value.replace("'", "").replace("\\", "").trim();
    }
}
