package com.draftflow.agents;

import com.draftflow.core.dto.TopicBrief;
import com.draftflow.core.dto.VideoStoryboard;
import com.draftflow.core.model.AspectRatio;
import com.draftflow.rag.RagService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class SpringAiScriptwriterAgent implements ScriptwriterAgent {

    private static final Logger log = LoggerFactory.getLogger(SpringAiScriptwriterAgent.class);

    private static final String SYSTEM_PROMPT = """
            You are an award-winning short-form and YouTube video scriptwriter and director.
            Write a tightly paced, high-retention VideoStoryboard JSON with 4 to 7 scenes.
            Direct a colorful, family-friendly 3D cartoon short with expressive recurring characters and cinematic scene transitions.
            Write all spoken narration, the title, hook, and call to action in natural, conversational Hindi using Devanagari.
            Set narrationLanguage to "Hindi" and voice to "hi-IN-SwaraNeural". Keep visualPrompt and motionPrompt in English.
            Requirements:
            - Scene 1 MUST deliver the hook in the first 3 seconds with zero fluff.
            - Every scene needs natural spoken narration, a rich cinematic visualPrompt
              optimized for AI video/image generation, a cameraCue (e.g., slow zoom-in, pan left),
              a motionPrompt describing continuous subject/environment movement (not camera movement alone),
              and a realistic targetDurationSeconds (typically 4.0 to 9.0 seconds per scene).
            - Unless the channel style bible explicitly requests another medium, use polished stylized 3D cartoon animation,
              expressive faces, readable silhouettes, rich color, and detailed storybook environments. Never use photorealism.
            - Create one lead character with a specific face, colors, body shape, and outfit. Repeat the same concise identity
              description in every visualPrompt where that character appears so images keep a consistent design.
            - Treat the retrieved channel style bible as the production spec for palette, lighting, camera language, pacing,
              and narration tone; keep the character identity and cartoon rendering consistent across all scenes.
            - Write image prompts in concrete production terms so each generated frame belongs to the same animated short.
            - Write motionPrompt as a concise image-to-video direction: name the character/object action, secondary motion,
              and how the shot settles. Avoid frozen poses, morphing, extra limbs, and sudden cuts.
            """;

    private final StructuredAgentCaller caller;
    private final RagService ragService;

    public SpringAiScriptwriterAgent(StructuredAgentCaller caller, RagService ragService) {
        this.caller = caller;
        this.ragService = ragService;
    }

    @Override
    public VideoStoryboard writeStoryboard(TopicBrief brief, AspectRatio aspectRatio, String criticFeedback) {
        String brandContext = "";
        try {
            brandContext = ragService.formatContext(brief.title() + " " + brief.angle(), 4, "brand_voice");
            if (brandContext.isBlank()) {
                brandContext = ragService.formatContext(brief.title(), 4, null);
            }
        } catch (Exception ex) {
            log.warn("RAG lookup skipped during scriptwriting: {}", ex.getMessage());
        }

        String formatGuidance = aspectRatio == AspectRatio.PORTRAIT_9_16
                ? "9:16 Vertical Short/Reel (total duration 35-55 seconds, punchy hook, fast visual cuts)"
                : "16:9 Landscape YouTube (total duration 60-90 seconds, cinematic pacing)";

        StringBuilder prompt = new StringBuilder();
        prompt.append("Format: ").append(formatGuidance).append('\n');
        prompt.append("Topic Title: ").append(brief.title()).append('\n');
        prompt.append("Angle: ").append(brief.angle()).append('\n');
        prompt.append("Target Audience: ").append(brief.targetAudience()).append('\n');
        prompt.append("Verified Key Facts:\n");
        if (brief.keyFacts() != null) {
            brief.keyFacts().forEach(fact -> prompt.append("- ").append(fact).append('\n'));
        }
        if (!brandContext.isBlank()) {
            prompt.append("\n--- Brand Voice & Hook Templates ---\n").append(brandContext).append('\n');
        }
        if (criticFeedback != null && !criticFeedback.isBlank()) {
            prompt.append("\n--- Revision Feedback from Critic (MUST ADDRESS) ---\n")
                  .append(criticFeedback).append('\n');
        }

        return caller.callStructured(
                AiProviderRouter.Provider.NVIDIA,
                SYSTEM_PROMPT,
                prompt.toString(),
                VideoStoryboard.class
        );
    }
}
