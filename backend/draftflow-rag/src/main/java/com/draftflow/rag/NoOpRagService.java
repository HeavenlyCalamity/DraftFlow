package com.draftflow.rag;

import java.util.List;

public class NoOpRagService implements RagService {

    @Override
    public int ingest(KnowledgeDocumentRequest request) {
        return 0;
    }

    @Override
    public List<KnowledgeMatch> search(String query, int topK, String category) {
        return List.of();
    }

    @Override
    public String formatContext(String query, int topK, String category) {
        return "";
    }

    @Override
    public boolean isTopicRecentlyCovered(String topicPrompt, double similarityThreshold) {
        return false;
    }

    @Override
    public void recordCoveredTopic(String pipelineRunId, String title, String summary, String niche) {
        // No-op when pgvector is disabled
    }
}
