package com.draftflow.rag;

import java.util.Map;

public record KnowledgeDocumentRequest(
        String title,
        String content,
        String category,
        String sourceUrl,
        Map<String, Object> metadata
) {}
