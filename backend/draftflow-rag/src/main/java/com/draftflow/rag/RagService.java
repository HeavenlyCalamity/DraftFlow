package com.draftflow.rag;

import java.util.List;

public interface RagService {

    int ingest(KnowledgeDocumentRequest request);

    List<KnowledgeMatch> search(String query, int topK, String category);

    String formatContext(String query, int topK, String category);

    boolean isTopicRecentlyCovered(String topicPrompt, double similarityThreshold);

    void recordCoveredTopic(String pipelineRunId, String title, String summary, String niche);
}
