package com.draftflow.agents;

import com.draftflow.core.dto.TopicBrief;
import com.draftflow.core.dto.VideoStoryboard;
import com.draftflow.core.model.PipelineRun;
import com.draftflow.core.model.PipelineStatus;
import com.draftflow.core.service.PipelineOrchestrationService;
import com.draftflow.core.service.WorkerJobQueueService;
import com.draftflow.rag.RagService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Coordinates the multi-agent editorial loop: Research -> Scriptwriter <-> Critic -> Enqueue Media Job.
 */
@Service
public class EditorialPipelineService {

    private static final Logger log = LoggerFactory.getLogger(EditorialPipelineService.class);

    private final PipelineOrchestrationService orchestrationService;
    private final WorkerJobQueueService workerJobQueueService;
    private final ResearchAgent researchAgent;
    private final ScriptwriterAgent scriptwriterAgent;
    private final CriticAgent criticAgent;
    private final RagService ragService;
    private final AgentProperties properties;
    private final ObjectMapper objectMapper;

    public EditorialPipelineService(
            PipelineOrchestrationService orchestrationService,
            WorkerJobQueueService workerJobQueueService,
            ResearchAgent researchAgent,
            ScriptwriterAgent scriptwriterAgent,
            CriticAgent criticAgent,
            RagService ragService,
            AgentProperties properties,
            ObjectMapper objectMapper
    ) {
        this.orchestrationService = orchestrationService;
        this.workerJobQueueService = workerJobQueueService;
        this.researchAgent = researchAgent;
        this.scriptwriterAgent = scriptwriterAgent;
        this.criticAgent = criticAgent;
        this.ragService = ragService;
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    public CompletableFuture<Void> triggerAsync(UUID pipelineRunId, boolean autoEnqueueRender) {
        return CompletableFuture.runAsync(
                () -> execute(pipelineRunId, autoEnqueueRender),
                command -> Thread.ofVirtual().name("editorial-" + pipelineRunId).start(command)
        );
    }

    public void execute(UUID pipelineRunId, boolean autoEnqueueRender) {
        String currentStage = "RESEARCH";
        try {
            PipelineRun run = orchestrationService.getEntity(pipelineRunId);
            if (run.getStatus() == PipelineStatus.FAILED) {
                orchestrationService.transitionStatus(
                        pipelineRunId, PipelineStatus.RESEARCHING, "RESEARCH_RETRY", "Retrying from failure");
            } else {
                orchestrationService.transitionStatus(
                        pipelineRunId, PipelineStatus.RESEARCHING, "RESEARCH_START", "Research agent started");
            }

            // 1. Research Agent
            TopicBrief brief = researchAgent.research(run.getTopicPrompt(), run.getNiche());
            orchestrationService.saveResearchBrief(pipelineRunId, toJson(brief));
            orchestrationService.recordStage(pipelineRunId, "RESEARCH", 1, "COMPLETED",
                    "Topic brief generated: " + brief.title());

            // 2. Scriptwriter <-> Critic Reflexion Loop
            int maxAttempts = 1 + Math.max(0, properties.getCritic().getMaxRevisions());
            String feedback = null;
            VideoStoryboard storyboard = null;
            CriticAgent.CritiqueResult critique = null;

            for (int attempt = 1; attempt <= maxAttempts; attempt++) {
                currentStage = "SCRIPTING";
                orchestrationService.transitionStatus(
                        pipelineRunId,
                        PipelineStatus.SCRIPTING,
                        "SCRIPTING_START",
                        attempt,
                        attempt == 1 ? "Drafting initial storyboard" : "Revising storyboard from critic feedback"
                );
                storyboard = scriptwriterAgent.writeStoryboard(brief, run.getAspectRatio(), feedback);
                orchestrationService.saveStoryboard(pipelineRunId, toJson(storyboard));

                currentStage = "CRITIQUE";
                orchestrationService.transitionStatus(
                        pipelineRunId,
                        PipelineStatus.CRITIQUE,
                        "CRITIQUE_START",
                        attempt,
                        "Evaluating storyboard quality & factual alignment"
                );
                critique = criticAgent.evaluate(brief, storyboard);
                orchestrationService.saveCritique(pipelineRunId, critique.score(), critique.feedback());
                orchestrationService.recordStage(
                        pipelineRunId,
                        "CRITIQUE",
                        attempt,
                        critique.approved() ? "COMPLETED" : "REVISION_REQUESTED",
                        "Score " + critique.score() + "/100: " + critique.feedback()
                );

                if (critique.approved()) {
                    break;
                }
                feedback = critique.feedback();
            }

            // 3. Index covered topic in RAG memory & optionally enqueue Kaggle render job
            try {
                ragService.recordCoveredTopic(pipelineRunId.toString(), brief.title(), brief.angle(), run.getNiche());
            } catch (Exception ragEx) {
                log.warn("Failed to record covered topic in RAG for run {}: {}", pipelineRunId, ragEx.getMessage());
            }

            if (autoEnqueueRender && storyboard != null) {
                currentStage = "ENQUEUE_MEDIA";
                RenderJobPayload payload = new RenderJobPayload(
                        pipelineRunId,
                        run.getAspectRatio().getLabel(),
                        run.getAspectRatio().getWidth(),
                        run.getAspectRatio().getHeight(),
                        storyboard,
                        brief
                );
                workerJobQueueService.enqueueRenderJob(pipelineRunId, toJson(payload));
            }
        } catch (Exception ex) {
            log.error("Editorial pipeline failed for run {} during {}: {}", pipelineRunId, currentStage, ex.getMessage(), ex);
            orchestrationService.markFailed(pipelineRunId, currentStage, ex.getMessage());
        }
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Failed to serialize pipeline payload", e);
        }
    }

    public record RenderJobPayload(
            UUID pipelineRunId,
            String aspectRatio,
            int width,
            int height,
            VideoStoryboard storyboard,
            TopicBrief brief
    ) {}
}
