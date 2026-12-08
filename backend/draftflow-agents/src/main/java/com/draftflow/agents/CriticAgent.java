package com.draftflow.agents;

import com.draftflow.core.dto.TopicBrief;
import com.draftflow.core.dto.VideoStoryboard;

public interface CriticAgent {
    CritiqueResult evaluate(TopicBrief brief, VideoStoryboard storyboard);

    record CritiqueResult(int score, boolean approved, String feedback) {}
}
