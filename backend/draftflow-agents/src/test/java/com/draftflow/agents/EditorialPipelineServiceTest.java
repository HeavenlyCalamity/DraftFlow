package com.draftflow.agents;

import com.draftflow.core.dto.SceneSpec;
import com.draftflow.core.dto.TopicBrief;
import com.draftflow.core.dto.VideoStoryboard;
import com.draftflow.core.model.AspectRatio;
import com.draftflow.core.model.PipelineRun;
import com.draftflow.core.model.PipelineStatus;
import com.draftflow.core.service.PipelineOrchestrationService;
import com.draftflow.core.service.WorkerJobQueueService;
import com.draftflow.rag.RagService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class EditorialPipelineServiceTest {

    @Test
    void runsResearchReflexionCritiqueLoopAndEnqueuesRenderJob() {
        UUID runId = UUID.randomUUID();
        PipelineRun run = new PipelineRun();
        run.setId(runId);
        run.setTopicPrompt("How Java Virtual Threads speed up AI pipelines");
        run.setNiche("Software Engineering");
        run.setAspectRatio(AspectRatio.PORTRAIT_9_16);
        run.setStatus(PipelineStatus.CREATED);

        PipelineOrchestrationService orchestration = mock(PipelineOrchestrationService.class);
        when(orchestration.getEntity(runId)).thenReturn(run);

        WorkerJobQueueService queueService = mock(WorkerJobQueueService.class);
        ResearchAgent researchAgent = mock(ResearchAgent.class);
        ScriptwriterAgent scriptwriterAgent = mock(ScriptwriterAgent.class);
        CriticAgent criticAgent = mock(CriticAgent.class);
        RagService ragService = mock(RagService.class);

        TopicBrief brief = new TopicBrief(
                "Java 21 Virtual Threads Explained",
                "10x API concurrency with 5 lines of Spring Boot",
                "Backend Java developers",
                List.of("Virtual threads are lightweight JVM-managed threads."),
                List.of("https://openjdk.org/jeps/444")
        );
        when(researchAgent.research(run.getTopicPrompt(), run.getNiche())).thenReturn(brief);

        VideoStoryboard draft1 = new VideoStoryboard(
                "Draft 1", "Did you know threads cost RAM?", "Follow for more", "upbeat",
                List.of(new SceneSpec(1, "Threads cost memory.", "Server rack", "zoom in", 5.0))
        );
        VideoStoryboard draft2 = new VideoStoryboard(
                "Final Cut", "Stop wasting RAM on platform threads!", "Subscribe now", "cyberpunk synth",
                List.of(new SceneSpec(1, "Stop wasting RAM on platform threads!", "Glowing JVM diagram", "fast zoom", 4.5))
        );
        when(scriptwriterAgent.writeStoryboard(brief, AspectRatio.PORTRAIT_9_16, null)).thenReturn(draft1);
        when(scriptwriterAgent.writeStoryboard(brief, AspectRatio.PORTRAIT_9_16, "Make hook punchier.")).thenReturn(draft2);

        when(criticAgent.evaluate(brief, draft1))
                .thenReturn(new CriticAgent.CritiqueResult(58, false, "Make hook punchier."));
        when(criticAgent.evaluate(brief, draft2))
                .thenReturn(new CriticAgent.CritiqueResult(92, true, "Sharp hook and clear visuals."));

        AgentProperties props = new AgentProperties();
        props.getCritic().setMaxRevisions(2);

        EditorialPipelineService service = new EditorialPipelineService(
                orchestration, queueService, researchAgent, scriptwriterAgent, criticAgent,
                ragService, props, new ObjectMapper()
        );

        service.execute(runId, true);

        verify(scriptwriterAgent, times(2)).writeStoryboard(eq(brief), eq(AspectRatio.PORTRAIT_9_16), any());
        verify(orchestration).saveCritique(runId, 92, "Sharp hook and clear visuals.");
        verify(ragService).recordCoveredTopic(runId.toString(), brief.title(), brief.angle(), run.getNiche());
        verify(queueService).enqueueRenderJob(eq(runId), argThat(json -> json.contains("Final Cut") && json.contains("1080")));
    }
}
