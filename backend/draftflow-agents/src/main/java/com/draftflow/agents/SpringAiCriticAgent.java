package com.draftflow.agents;

import com.draftflow.core.dto.SceneSpec;
import com.draftflow.core.dto.TopicBrief;
import com.draftflow.core.dto.VideoStoryboard;
import com.draftflow.rag.RagService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class SpringAiCriticAgent implements CriticAgent {

    private static final Logger log = LoggerFactory.getLogger(SpringAiCriticAgent.class);

    private static final String SYSTEM_PROMPT = """
            You are a strict executive producer and fact-checker.
            Evaluate the VideoStoryboard against the TopicBrief on a 0-100 scale across:
            1. Hook strength (does the opening immediately arrest attention?)
            2. Factual alignment (are claims grounded in the TopicBrief facts without hallucinations?)
            3. Personal channel style adherence (does each scene follow the supplied style bible consistently?)
            4. Animation direction (does every motionPrompt describe plausible continuous subject movement?)
            5. Visual prompt clarity (are scene visualPrompts concrete, filmable, and non-repetitive?)
            6. Pacing, narration quality, and CTA.
            Request specific changes when the style bible is ignored, scenes repeat, motion is missing, or visual direction is vague.
            Return JSON with score (0-100), approved (boolean), and concise actionable feedback.
            """;

    private final StructuredAgentCaller caller;
    private final AgentProperties properties;
    private final RagService ragService;

    public SpringAiCriticAgent(StructuredAgentCaller caller, AgentProperties properties, RagService ragService) {
        this.caller = caller;
        this.properties = properties;
        this.ragService = ragService;
    }

    @Override
    public CritiqueResult evaluate(TopicBrief brief, VideoStoryboard storyboard) {
        StringBuilder prompt = new StringBuilder();
        try {
            String styleBible = ragService.formatContext(brief.title() + " " + brief.angle(), 5, "brand_voice");
            if (!styleBible.isBlank()) {
                prompt.append("Personal Channel Style Bible (follow this as the creative brief):\n")
                        .append(styleBible).append("\n\n");
            }
        } catch (Exception ex) {
            log.warn("Style-bible lookup skipped during critique: {}", ex.getMessage());
        }
        prompt.append("Topic Title: ").append(brief.title()).append('\n');
        prompt.append("Verified Key Facts:\n");
        if (brief.keyFacts() != null) {
            brief.keyFacts().forEach(f -> prompt.append("- ").append(f).append('\n'));
        }
        prompt.append("\nStoryboard Title: ").append(storyboard.title()).append('\n');
        prompt.append("Hook: ").append(storyboard.hook()).append('\n');
        prompt.append("CTA: ").append(storyboard.callToAction()).append('\n');
        prompt.append("Scenes:\n");
        if (storyboard.scenes() != null) {
            for (SceneSpec scene : storyboard.scenes()) {
                prompt.append("  Scene ").append(scene.sceneNumber())
                        .append(" (").append(scene.targetDurationSeconds()).append("s): ")
                        .append(scene.narration())
                        .append(" | Visual: ").append(scene.visualPrompt())
                        .append(" | Motion: ")
                        .append(scene.motionPrompt() == null || scene.motionPrompt().isBlank()
                                ? "[MISSING]"
                                : scene.motionPrompt())
                        .append('\n');
            }
        }

        CritiqueResult raw = caller.callStructured(
                AiProviderRouter.Provider.GEMINI,
                SYSTEM_PROMPT,
                prompt.toString(),
                CritiqueResult.class
        );

        int boundedScore = Math.max(0, Math.min(100, raw.score()));
        boolean approved = boundedScore >= properties.getCritic().getMinPassingScore();
        return new CritiqueResult(boundedScore, approved, raw.feedback());
    }
}
