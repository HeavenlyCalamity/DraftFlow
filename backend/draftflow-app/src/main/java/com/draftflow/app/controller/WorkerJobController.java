package com.draftflow.app.controller;

import com.draftflow.core.dto.WorkerClaimRequest;
import com.draftflow.core.dto.WorkerJobAssignment;
import com.draftflow.core.dto.WorkerJobCompleteRequest;
import com.draftflow.core.dto.WorkerJobFailRequest;
import com.draftflow.core.service.WorkerJobQueueService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/worker/jobs")
public class WorkerJobController {

    private final WorkerJobQueueService workerJobQueueService;

    public WorkerJobController(WorkerJobQueueService workerJobQueueService) {
        this.workerJobQueueService = workerJobQueueService;
    }

    @PostMapping("/claim")
    public ResponseEntity<WorkerJobAssignment> claimNext(@Valid @RequestBody WorkerClaimRequest request) {
        return workerJobQueueService.claimNextJob(request.workerId())
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    @PostMapping("/{jobId}/heartbeat")
    public ResponseEntity<Void> heartbeat(
            @PathVariable UUID jobId,
            @Valid @RequestBody WorkerClaimRequest request
    ) {
        workerJobQueueService.heartbeat(jobId, request.workerId());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{jobId}/complete")
    public ResponseEntity<Void> complete(
            @PathVariable UUID jobId,
            @RequestBody(required = false) WorkerJobCompleteRequest request
    ) {
        workerJobQueueService.completeJob(jobId, request);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{jobId}/fail")
    public ResponseEntity<Void> fail(
            @PathVariable UUID jobId,
            @Valid @RequestBody WorkerJobFailRequest request
    ) {
        workerJobQueueService.failJob(jobId, request);
        return ResponseEntity.noContent().build();
    }
}
