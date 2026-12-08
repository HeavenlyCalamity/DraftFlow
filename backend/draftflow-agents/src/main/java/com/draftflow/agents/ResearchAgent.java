package com.draftflow.agents;

import com.draftflow.core.dto.TopicBrief;

public interface ResearchAgent {
    TopicBrief research(String topicPrompt, String niche);
}
