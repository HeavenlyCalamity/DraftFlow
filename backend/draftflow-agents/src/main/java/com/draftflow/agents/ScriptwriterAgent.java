package com.draftflow.agents;

import com.draftflow.core.dto.TopicBrief;
import com.draftflow.core.dto.VideoStoryboard;
import com.draftflow.core.model.AspectRatio;

public interface ScriptwriterAgent {
    VideoStoryboard writeStoryboard(TopicBrief brief, AspectRatio aspectRatio, String criticFeedback);
}
