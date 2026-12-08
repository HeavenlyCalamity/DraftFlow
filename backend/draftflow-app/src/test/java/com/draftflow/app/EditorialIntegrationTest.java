package com.draftflow.app;

import com.draftflow.agents.CriticAgent;
import com.draftflow.agents.ResearchAgent;
import com.draftflow.agents.ScriptwriterAgent;
import com.draftflow.core.dto.SceneSpec;
import com.draftflow.core.dto.TopicBrief;
import com.draftflow.core.dto.VideoStoryboard;
import com.draftflow.core.model.AspectRatio;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class EditorialIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private ResearchAgent researchAgent;

    @MockitoBean
    private ScriptwriterAgent scriptwriterAgent;

    @MockitoBean
    private CriticAgent criticAgent;

    @Test
    void providerStatusKnowledgeAndEditorialRunEndpoints() throws Exception {
        mockMvc.perform(get("/api/providers/status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.geminiConfigured").value(false))
                .andExpect(jsonPath("$.nvidiaConfigured").value(false));

        mockMvc.perform(post("/api/knowledge/documents")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Tone Guide",
                                  "content": "Keep narration concise and energetic.",
                                  "category": "brand_voice"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.title").value("Tone Guide"));

        mockMvc.perform(get("/api/knowledge/search").param("q", "narration"))
                .andExpect(status().isOk());

        TopicBrief brief = new TopicBrief(
                "Why Render + Kaggle Works",
                "Zero-cost full-stack AI video automation",
                "Indie developers",
                List.of("Pull queues bypass inbound port restrictions."),
                List.of("https://render.com")
        );
        VideoStoryboard storyboard = new VideoStoryboard(
                "Zero-Cost AI Video Stack",
                "Build an AI video studio for $0!",
                "Star the repo",
                "lo-fi synth",
                List.of(new SceneSpec(1, "Build an AI video studio for zero dollars.", "Cloud architecture diagram", "pan right", 5.0))
        );
        when(researchAgent.research(any(), any())).thenReturn(brief);
        when(scriptwriterAgent.writeStoryboard(eq(brief), eq(AspectRatio.PORTRAIT_9_16), any())).thenReturn(storyboard);
        when(criticAgent.evaluate(brief, storyboard)).thenReturn(new CriticAgent.CritiqueResult(89, true, "Great pacing."));

        MvcResult created = mockMvc.perform(post("/api/pipelines")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "topicPrompt": "Zero-cost AI video stack on Render and Kaggle",
                                  "niche": "Cloud Architecture",
                                  "aspectRatio": "PORTRAIT_9_16"
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();

        String runId = objectMapper.readTree(created.getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(post("/api/pipelines/{id}/run", runId))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("STARTED"));

        // Poll briefly until virtual thread finishes editorial stages and enqueues media job
        String finalStatus = "";
        for (int i = 0; i < 30; i++) {
            MvcResult res = mockMvc.perform(get("/api/pipelines/{id}", runId))
                    .andExpect(status().isOk())
                    .andReturn();
            finalStatus = objectMapper.readTree(res.getResponse().getContentAsString()).get("status").asText();
            if ("AWAITING_MEDIA".equals(finalStatus)) {
                break;
            }
            Thread.sleep(100);
        }

        mockMvc.perform(get("/api/pipelines/{id}", runId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("AWAITING_MEDIA"))
                .andExpect(jsonPath("$.criticScore").value(89));
    }
}
