package com.draftflow.rag;

import java.util.Map;

public record KnowledgeMatch(
        String id,
        String content,
        Map<String, Object> metadata,
        Double score
) {}
