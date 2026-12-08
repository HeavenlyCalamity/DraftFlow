package com.draftflow.agents;

import com.draftflow.core.dto.TopicBrief;
import com.draftflow.rag.RagProperties;
import com.draftflow.rag.RagService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

@Service
public class SpringAiResearchAgent implements ResearchAgent {

    private static final Logger log = LoggerFactory.getLogger(SpringAiResearchAgent.class);

    private static final String SYSTEM_PROMPT = """
            You are an elite viral content researcher for DraftFlow.
            Synthesize verified facts, a compelling fresh angle, and a concrete target audience
            into a concise TopicBrief JSON object. Do not invent URLs; only include real URLs
            present in the grounded search results or knowledge context.
            """;

    private final StructuredAgentCaller caller;
    private final GeminiSearchGroundingClient searchClient;
    private final RagService ragService;
    private final RagProperties ragProperties;

    public SpringAiResearchAgent(
            StructuredAgentCaller caller,
            GeminiSearchGroundingClient searchClient,
            RagService ragService,
            RagProperties ragProperties
    ) {
        this.caller = caller;
        this.searchClient = searchClient;
        this.ragService = ragService;
        this.ragProperties = ragProperties;
    }

    @Override
    public TopicBrief research(String topicPrompt, String niche) {
        boolean recentlyCovered = false;
        String ragContext = "";
        try {
            recentlyCovered = ragService.isTopicRecentlyCovered(
                    topicPrompt, ragProperties.getDuplicateTopicThreshold());
            ragContext = ragService.formatContext(topicPrompt, 5, null);
        } catch (Exception ex) {
            log.warn("RAG lookup skipped during research: {}", ex.getMessage());
        }
        var grounded = searchClient.search(topicPrompt, niche);

        StringBuilder prompt = new StringBuilder();
        prompt.append("Niche: ").append(niche).append('\n');
        prompt.append("Topic Request: ").append(topicPrompt).append('\n');
        if (recentlyCovered) {
            prompt.append("NOTE: A very similar topic was previously covered. ")
                  .append("Find a distinctly fresh angle or contrarian perspective.\n");
        }
        if (!ragContext.isBlank()) {
            prompt.append("\n--- Brand & Knowledge Base Context ---\n").append(ragContext).append('\n');
        }
        grounded.ifPresent(res -> {
            prompt.append("\n--- Live Web Search Findings ---\n").append(res.summary()).append('\n');
            if (!res.sourceUrls().isEmpty()) {
                prompt.append("Verified Source URLs:\n");
                res.sourceUrls().forEach(u -> prompt.append("- ").append(u).append('\n'));
            }
        });

        TopicBrief brief = caller.callStructured(
                AiProviderRouter.Provider.GEMINI,
                SYSTEM_PROMPT,
                prompt.toString(),
                TopicBrief.class
        );

        Set<String> mergedUrls = new LinkedHashSet<>();
        if (brief.sourceUrls() != null) {
            mergedUrls.addAll(brief.sourceUrls());
        }
        grounded.ifPresent(res -> mergedUrls.addAll(res.sourceUrls()));

        return new TopicBrief(
                brief.title(),
                brief.angle(),
                brief.targetAudience(),
                brief.keyFacts() != null ? brief.keyFacts() : List.of(),
                new ArrayList<>(mergedUrls)
        );
    }
}
