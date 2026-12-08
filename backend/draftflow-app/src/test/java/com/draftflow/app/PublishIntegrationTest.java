package com.draftflow.app;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PublishIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void storyboardEditMetadataGenerationAndDryRunPublish() throws Exception {
        MvcResult created = mockMvc.perform(post("/api/pipelines")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "topicPrompt": "Java 21 Structured Concurrency",
                                  "niche": "Backend Engineering",
                                  "aspectRatio": "PORTRAIT_9_16"
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();

        String runId = objectMapper.readTree(created.getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(put("/api/pipelines/{id}/storyboard", runId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Structured Concurrency in 40 Seconds",
                                  "hook": "Stop leaking background threads!",
                                  "callToAction": "Follow for more Java tips",
                                  "musicMood": "minimal synth",
                                  "scenes": [
                                    {
                                      "sceneNumber": 1,
                                      "narration": "Stop leaking background threads in Java.",
                                      "visualPrompt": "Clean glowing code architecture",
                                      "cameraCue": "zoom in",
                                      "targetDurationSeconds": 4.5
                                    }
                                  ]
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.storyboardJson").exists());

        mockMvc.perform(post("/api/pipelines/{id}/metadata", runId)
                        .param("platform", "YOUTUBE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.platform").value("YOUTUBE"))
                .andExpect(jsonPath("$.title").value("Structured Concurrency in 40 Seconds"));

        mockMvc.perform(post("/api/pipelines/{id}/publish", runId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "platform": "YOUTUBE",
                                  "dryRun": true
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.platform").value("YOUTUBE"))
                .andExpect(jsonPath("$.status").value("DRY_RUN_EXPORTED"));

        mockMvc.perform(get("/api/pipelines/{id}/publish-records", runId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
    }
}
