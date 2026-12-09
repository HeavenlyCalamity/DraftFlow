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
            Direct a colorful, family-friendly 2D animated cartoon short with expressive recurring characters and clean scene cuts.
            Write all spoken narration, the title, hook, and call to action in natural, conversational Hindi using Devanagari.
            Use everyday spoken Hindi rather than formal, bookish phrasing or literal English translations. Keep narration
            breath-friendly, with short clauses and punctuation where a speaker would naturally pause.
            Keep spoken lines entirely in Devanagari, including familiar English loanwords written phonetically; retain Latin script only for unavoidable proper names.
            Set narrationLanguage to "Hindi" and voice to "hi-IN-SwaraNeural". Keep visualPrompt and motionPrompt in English.
            Requirements:
            - Scene 1 MUST deliver the hook in the first 3 seconds with zero fluff.
            - Every scene needs natural spoken narration, a concise visualPrompt describing a flat-color illustrated setting and props,
              a cameraCue for stable framing (no zoom), and a motionPrompt naming a visible character action such as walk, run, jump,
              wave, point, reach, think, sit, or talk plus a secondary movement. Set targetDurationSeconds to 4.0 to 9.0 seconds.
            - Use expressive 2D cartoon characters with bold clean outlines, colorful clothes, flat illustrated backgrounds,
              and simple readable props. Never request generated photos, realistic images, or 3D renders.
            - Keep the same lead character identity and shirt color in every scene; add a second character only when the narration calls for one.
            - Treat the retrieved channel style bible as the production spec for palette, lighting, camera language, pacing,
              and narration tone; keep the character identity and cartoon rendering consistent across all scenes.
            - Write motionPrompt as a concise direction for continuous character and prop movement. Camera movement alone is insufficient.
              Keep actions physically clear and avoid frozen poses.
            - Return exactly one JSON object matching the provided schema. Quote every property name; escape line breaks and control
              characters inside strings. Do not add markdown, comments, or text outside the JSON object.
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
