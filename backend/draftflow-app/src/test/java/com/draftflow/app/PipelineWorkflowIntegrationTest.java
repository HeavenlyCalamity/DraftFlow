package com.draftflow.app;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PipelineWorkflowIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void fullPullWorkerQueueLifecycleAndApproval() throws Exception {
        // 1. Create pipeline run
        MvcResult createResult = mockMvc.perform(post("/api/pipelines")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "topicPrompt": "3 AI tools replacing manual video editing in 2026",
                                  "niche": "AI & Tech",
                                  "aspectRatio": "PORTRAIT_9_16",
                                  "autoApprove": false
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("CREATED"))
                .andReturn();

        String runId = objectMapper.readTree(createResult.getResponse().getContentAsString())
                .get("id").asText();

        // 2. Enqueue media render job
        mockMvc.perform(post("/api/pipelines/{id}/enqueue-render", runId))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("PENDING"));

        // 3. Reject worker claim without secret
        mockMvc.perform(post("/api/worker/jobs/claim")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"workerId\":\"kaggle-p100-1\"}"))
                .andExpect(status().isUnauthorized());

        // 4. Claim job with valid secret
        MvcResult claimResult = mockMvc.perform(post("/api/worker/jobs/claim")
                        .header("X-Worker-Secret", "test-worker-secret")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"workerId\":\"kaggle-p100-1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pipelineRunId").value(runId))
                .andExpect(jsonPath("$.attempt").value(1))
                .andReturn();

        JsonNode assignment = objectMapper.readTree(claimResult.getResponse().getContentAsString());
        String jobId = assignment.get("jobId").asText();
        assertThat(assignment.get("videoStorageKey").asText()).isEqualTo("runs/" + runId + "/video.mp4");

        // 5. No further pending jobs
        mockMvc.perform(post("/api/worker/jobs/claim")
                        .header("X-Worker-Secret", "test-worker-secret")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"workerId\":\"kaggle-p100-2\"}"))
                .andExpect(status().isNoContent());

        // 6. Heartbeat
        mockMvc.perform(post("/api/worker/jobs/{jobId}/heartbeat", jobId)
                        .header("X-Worker-Secret", "test-worker-secret")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"workerId\":\"kaggle-p100-1\"}"))
                .andExpect(status().isNoContent());

        // 7. Simulate transient failure -> requeued
        mockMvc.perform(post("/api/worker/jobs/{jobId}/fail", jobId)
                        .header("X-Worker-Secret", "test-worker-secret")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"errorMessage\":\"GPU OOM\",\"retryable\":true}"))
                .andExpect(status().isNoContent());

        // 8. Re-claim attempt 2 and complete
        mockMvc.perform(post("/api/worker/jobs/claim")
                        .header("X-Worker-Secret", "test-worker-secret")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"workerId\":\"kaggle-t4-2\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.attempt").value(2));

        mockMvc.perform(post("/api/worker/jobs/{jobId}/complete", jobId)
                        .header("X-Worker-Secret", "test-worker-secret")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"videoSizeBytes\":1048576,\"durationSeconds\":42.5,\"thumbnailSizeBytes\":65536}"))
                .andExpect(status().isNoContent());

        // 9. Verify pipeline awaits approval & has 2 media assets
        mockMvc.perform(get("/api/pipelines/{id}", runId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("AWAITING_APPROVAL"))
                .andExpect(jsonPath("$.assets.length()").value(2));

        // 10. Approve run
        mockMvc.perform(post("/api/pipelines/{id}/approve", runId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("READY_TO_PUBLISH"));
    }
}
