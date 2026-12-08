package com.draftflow.agents;

import com.fasterxml.jackson.databind.JsonNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Uses Gemini's native generateContent endpoint with Google Search Grounding enabled
 * so the ResearchAgent obtains up-to-date facts and verifiable citations.
 */
@Service
public class GeminiSearchGroundingClient {

    private static final Logger log = LoggerFactory.getLogger(GeminiSearchGroundingClient.class);

    private final AgentProperties properties;
    private final RestClient restClient;

    public GeminiSearchGroundingClient(AgentProperties properties) {
        this.properties = properties;
        this.restClient = RestClient.builder().build();
    }

    public record GroundedSearchResult(String summary, List<String> sourceUrls) {}

    public Optional<GroundedSearchResult> search(String query, String niche) {
        AgentProperties.GeminiConfig gemini = properties.getGemini();
        if (!gemini.isSearchGroundingEnabled() || !StringUtils.hasText(gemini.getApiKey())) {
            return Optional.empty();
        }

        String url = normalizeBaseUrl(gemini.getBaseUrl())
                + "/models/" + gemini.getModel() + ":generateContent";
        String prompt = """
                Research the following video topic in the "%s" niche using live web search.
                Provide verified recent facts, statistics, concrete examples, and key talking points.
                Topic: %s
                """.formatted(niche, query);

        Map<String, Object> body = Map.of(
                "contents", List.of(Map.of("parts", List.of(Map.of("text", prompt)))),
                "tools", List.of(Map.of("google_search", Map.of()))
        );

        try {
            JsonNode response = restClient.post()
                    .uri(url)
                    .header("x-goog-api-key", gemini.getApiKey())
                    .body(body)
                    .retrieve()
                    .body(JsonNode.class);

            if (response == null) {
                return Optional.empty();
            }
            return parseResponse(response);
        } catch (Exception ex) {
            log.warn("Gemini search grounding failed (falling back to standard LLM): {}", ex.getMessage());
            return Optional.empty();
        }
    }

    Optional<GroundedSearchResult> parseResponse(JsonNode response) {
        JsonNode candidates = response.path("candidates");
        if (!candidates.isArray() || candidates.isEmpty()) {
            return Optional.empty();
        }

        JsonNode firstCandidate = candidates.get(0);
        StringBuilder textBuilder = new StringBuilder();
        JsonNode parts = firstCandidate.path("content").path("parts");
        if (parts.isArray()) {
            for (JsonNode part : parts) {
                String text = part.path("text").asText("");
                if (!text.isBlank()) {
                    textBuilder.append(text).append('\n');
                }
            }
        }

        Set<String> urls = new LinkedHashSet<>();
        JsonNode chunks = firstCandidate.path("groundingMetadata").path("groundingChunks");
        if (chunks.isArray()) {
            for (JsonNode chunk : chunks) {
                String uri = chunk.path("web").path("uri").asText("");
                if (!uri.isBlank()) {
                    urls.add(uri);
                }
            }
        }

        String summary = textBuilder.toString().trim();
        if (summary.isBlank()) {
            return Optional.empty();
        }
        return Optional.of(new GroundedSearchResult(summary, new ArrayList<>(urls)));
    }

    private String normalizeBaseUrl(String baseUrl) {
        return baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
    }
}
