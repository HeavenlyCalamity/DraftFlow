package com.draftflow.agents;

import com.draftflow.core.dto.PlatformMetadata;
import com.draftflow.core.dto.TopicBrief;
import com.draftflow.core.dto.VideoStoryboard;
import com.draftflow.core.model.PlatformType;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class PlatformMetadataAgent {

    private static final String SYSTEM_PROMPT = """
            You are a social growth strategist optimizing titles, descriptions, hashtags,
            and thumbnail hooks for maximum CTR and retention on the target platform.
            Return a clean PlatformMetadata JSON object tailored to the platform's conventions.
            """;

    private final StructuredAgentCaller caller;
    private final AiProviderRouter providerRouter;

    public PlatformMetadataAgent(StructuredAgentCaller caller, AiProviderRouter providerRouter) {
        this.caller = caller;
        this.providerRouter = providerRouter;
    }

    public PlatformMetadata generate(TopicBrief brief, VideoStoryboard storyboard, PlatformType platform) {
        if (!providerRouter.isAnyProviderAvailable()) {
            return fallbackMetadata(brief, storyboard, platform);
        }

        String title = storyboard != null ? storyboard.title() : (brief != null ? brief.title() : "DraftFlow Video");
        String hook = storyboard != null ? storyboard.hook() : "";
        String cta = storyboard != null ? storyboard.callToAction() : "";
        String angle = brief != null ? brief.angle() : "";

        String prompt = """
                Target Platform: %s
                Title: %s
                Angle: %s
                Opening Hook: %s
                CTA: %s
                """.formatted(platform.name(), title, angle, hook, cta);

        return caller.callStructured(
                AiProviderRouter.Provider.NVIDIA,
                SYSTEM_PROMPT,
                prompt,
                PlatformMetadata.class
        );
    }

    private PlatformMetadata fallbackMetadata(TopicBrief brief, VideoStoryboard storyboard, PlatformType platform) {
        String title = storyboard != null && storyboard.title() != null
                ? storyboard.title()
                : (brief != null && brief.title() != null ? brief.title() : "AI Generated Video");
        String desc = (storyboard != null ? storyboard.hook() + "\n\n" + storyboard.callToAction() : title).trim();
        return new PlatformMetadata(
                platform,
                title,
                desc,
                List.of("#AI", "#Automation", "#DraftFlow"),
                storyboard != null ? storyboard.hook() : title,
                storyboard != null ? storyboard.callToAction() : "What do you think?"
        );
    }
}
