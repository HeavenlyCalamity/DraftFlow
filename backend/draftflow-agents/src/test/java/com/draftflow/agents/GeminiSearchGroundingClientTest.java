package com.draftflow.agents;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class GeminiSearchGroundingClientTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void parsesGroundedSummaryAndUrls() throws Exception {
        String json = """
                {
                  "candidates": [
                    {
                      "content": {
                        "parts": [
                          { "text": "Java 21 introduced virtual threads for lightweight concurrency." }
                        ]
                      },
                      "groundingMetadata": {
                        "groundingChunks": [
                          { "web": { "uri": "https://openjdk.org/jeps/444", "title": "JEP 444" } },
                          { "web": { "uri": "https://spring.io/blog", "title": "Spring Blog" } }
                        ]
                      }
                    }
                  ]
                }
                """;

        GeminiSearchGroundingClient client = new GeminiSearchGroundingClient(new AgentProperties());
        JsonNode root = objectMapper.readTree(json);
        var result = client.parseResponse(root);

        assertThat(result).isPresent();
        assertThat(result.get().summary()).contains("Java 21");
        assertThat(result.get().sourceUrls())
                .containsExactly("https://openjdk.org/jeps/444", "https://spring.io/blog");
    }
}
