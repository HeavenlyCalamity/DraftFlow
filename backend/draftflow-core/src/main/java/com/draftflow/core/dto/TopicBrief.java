package com.draftflow.core.dto;

import java.util.List;

public record TopicBrief(
        String title,
        String angle,
        String targetAudience,
        List<String> keyFacts,
        List<String> sourceUrls
) {}
