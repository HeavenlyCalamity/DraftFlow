package com.draftflow.app.controller;

import com.draftflow.agents.EditorialPipelineService;
import com.draftflow.core.dto.CreatePipelineRequest;
import com.draftflow.core.dto.PipelineRunResponse;
import com.draftflow.core.dto.VideoStoryboard;
import com.draftflow.core.model.PipelineStatus;
import com.draftflow.core.model.WorkerJob;
import com.draftflow.core.service.PipelineOrchestrationService;
import com.draftflow.core.service.WorkerJobQueueService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@RestController
@RequestMapping("/api/pipelines")
public class PipelineController {

    private static final long SSE_TIMEOUT_MILLIS = 660_000L;
    private static final int SSE_POLL_COUNT = 40;
    private static final long SSE_POLL_INTERVAL_MILLIS = 15_000L;

    private static final Set<PipelineStatus> SSE_STOP_STATES = EnumSet.of(
            PipelineStatus.AWAITING_APPROVAL,
            PipelineStatus.READY_TO_PUBLISH,
            PipelineStatus.PUBLISHED,
            PipelineStatus.FAILED
    );

    private final PipelineOrchestrationService orchestrationService;
    private final WorkerJobQueueService workerJobQueueService;
    private final EditorialPipelineService editorialPipelineService;
    private final ObjectMapper objectMapper;

    public PipelineController(
            PipelineOrchestrationService orchestrationService,
            WorkerJobQueueService workerJobQueueService,
            EditorialPipelineService editorialPipelineService,
            ObjectMapper objectMapper
    ) {
        this.orchestrationService = orchestrationService;
        this.workerJobQueueService = workerJobQueueService;
        this.editorialPipelineService = editorialPipelineService;
        this.objectMapper = objectMapper;
    }

    @PostMapping
    public ResponseEntity<PipelineRunResponse> create(@Valid @RequestBody CreatePipelineRequest request) {
        PipelineRunResponse response = orchestrationService.createRun(request);
        if (Boolean.TRUE.equals(request.startImmediately())) {
            editorialPipelineService.triggerAsync(response.id(), true);
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping
    public List<PipelineRunResponse> list() {
        return orchestrationService.listRuns();
    }

    @GetMapping("/{id}")
    public PipelineRunResponse get(@PathVariable UUID id) {
        return orchestrationService.getRun(id);
    }

    @PostMapping("/{id}/run")
    public ResponseEntity<Map<String, Object>> runEditorial(
            @PathVariable UUID id,
            @RequestParam(defaultValue = "true") boolean autoEnqueueRender
    ) {
        orchestrationService.getEntity(id);
        editorialPipelineService.triggerAsync(id, autoEnqueueRender);
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(Map.of(
                "pipelineRunId", id,
                "status", "STARTED",
                "autoEnqueueRender", autoEnqueueRender
        ));
    }

    @GetMapping(value = "/{id}/events", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter streamEvents(@PathVariable UUID id) {
        orchestrationService.getEntity(id);
        SseEmitter emitter = new SseEmitter(SSE_TIMEOUT_MILLIS);
        Thread.ofVirtual().name("sse-" + id).start(() -> {
            try {
                String lastDigest = "";
                for (int i = 0; i < SSE_POLL_COUNT; i++) {
                    PipelineRunResponse snapshot = orchestrationService.getRun(id);
                    String digest = snapshot.status() + "|" + snapshot.stages().size() + "|" + snapshot.updatedAt();
                    if (!digest.equals(lastDigest)) {
                        emitter.send(SseEmitter.event().name("pipeline").data(snapshot));
                        lastDigest = digest;
                    } else {
                        // Keep the stream alive through slow provider calls and idle pipeline stages.
                        emitter.send(SseEmitter.event().comment("keep-alive"));
                    }
                    if (SSE_STOP_STATES.contains(snapshot.status())) {
                        emitter.complete();
                        return;
                    }
                    Thread.sleep(SSE_POLL_INTERVAL_MILLIS);
                }
                emitter.complete();
            } catch (Exception ex) {
                emitter.completeWithError(ex);
            }
        });
        return emitter;
    }

    @PostMapping("/{id}/enqueue-render")
    public ResponseEntity<Map<String, Object>> enqueueRender(
            @PathVariable UUID id,
            @RequestBody(required = false) Map<String, Object> body
    ) {
        String payload = body != null && body.get("payloadJson") != null
                ? String.valueOf(body.get("payloadJson"))
                : null;
        WorkerJob job = workerJobQueueService.enqueueRenderJob(id, payload);
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(Map.of(
                "jobId", job.getId(),
                "pipelineRunId", job.getPipelineRunId(),
                "status", job.getStatus().name()
        ));
    }

    @PutMapping("/{id}/storyboard")
    public PipelineRunResponse updateStoryboard(
            @PathVariable UUID id,
            @RequestBody VideoStoryboard storyboard
    ) throws JsonProcessingException {
        orchestrationService.saveStoryboard(id, objectMapper.writeValueAsString(storyboard));
        return orchestrationService.getRun(id);
    }

    @PostMapping("/{id}/approve")
    public PipelineRunResponse approve(@PathVariable UUID id) {
        return orchestrationService.approveRun(id);
    }
}
