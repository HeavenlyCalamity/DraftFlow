package com.draftflow.core.service;

import com.draftflow.core.dto.WorkerJobAssignment;
import com.draftflow.core.dto.WorkerJobCompleteRequest;
import com.draftflow.core.dto.WorkerJobFailRequest;
import com.draftflow.core.model.MediaAsset;
import com.draftflow.core.model.MediaAssetType;
import com.draftflow.core.model.PipelineRun;
import com.draftflow.core.model.PipelineStatus;
import com.draftflow.core.model.WorkerJob;
import com.draftflow.core.model.WorkerJobStatus;
import com.draftflow.core.model.WorkerJobType;
import com.draftflow.core.port.ObjectStoragePort;
import com.draftflow.core.repository.MediaAssetRepository;
import com.draftflow.core.repository.PipelineRunRepository;
import com.draftflow.core.repository.WorkerJobRepository;
import com.draftflow.core.state.PipelineStateMachine;
import com.draftflow.core.state.ResourceNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@Service
public class WorkerJobQueueService {

    private final WorkerJobRepository workerJobRepository;
    private final PipelineRunRepository pipelineRunRepository;
    private final MediaAssetRepository mediaAssetRepository;
    private final PipelineOrchestrationService orchestrationService;
    private final PipelineStateMachine stateMachine;
    private final ObjectStoragePort objectStoragePort;

    public WorkerJobQueueService(
            WorkerJobRepository workerJobRepository,
            PipelineRunRepository pipelineRunRepository,
            MediaAssetRepository mediaAssetRepository,
            PipelineOrchestrationService orchestrationService,
            PipelineStateMachine stateMachine,
            ObjectStoragePort objectStoragePort
    ) {
        this.workerJobRepository = workerJobRepository;
        this.pipelineRunRepository = pipelineRunRepository;
        this.mediaAssetRepository = mediaAssetRepository;
        this.orchestrationService = orchestrationService;
        this.stateMachine = stateMachine;
        this.objectStoragePort = objectStoragePort;
    }

    @Transactional
    public WorkerJob enqueueRenderJob(UUID pipelineRunId, String payloadJson) {
        PipelineRun run = orchestrationService.getEntity(pipelineRunId);
        if (run.getStatus() != PipelineStatus.AWAITING_MEDIA) {
            orchestrationService.transitionStatus(
                    pipelineRunId,
                    PipelineStatus.AWAITING_MEDIA,
                    "ENQUEUE_MEDIA",
                    "Queued render job for GPU worker"
            );
        }

        WorkerJob job = new WorkerJob();
        job.setPipelineRunId(pipelineRunId);
        job.setJobType(WorkerJobType.RENDER_VIDEO);
        job.setStatus(WorkerJobStatus.PENDING);
        job.setPayloadJson(payloadJson != null && !payloadJson.isBlank() ? payloadJson : defaultPayload(run));
        job.setOutputAssetKey("runs/" + pipelineRunId + "/video.mp4");
        job.setThumbnailAssetKey("runs/" + pipelineRunId + "/thumbnail.jpg");

        return workerJobRepository.save(job);
    }

    @Transactional
    public Optional<WorkerJobAssignment> claimNextJob(String workerId) {
        Optional<WorkerJob> pendingOpt = workerJobRepository.findFirstByStatusOrderByCreatedAtAsc(WorkerJobStatus.PENDING);
        if (pendingOpt.isEmpty()) {
            return Optional.empty();
        }

        WorkerJob job = pendingOpt.get();
        Instant now = Instant.now();
        job.setStatus(WorkerJobStatus.CLAIMED);
        job.setWorkerId(workerId);
        job.setAttempt(job.getAttempt() + 1);
        job.setClaimedAt(now);
        job.setHeartbeatAt(now);
        WorkerJob saved = workerJobRepository.save(job);

        PipelineRun run = orchestrationService.getEntity(saved.getPipelineRunId());
        if (stateMachine.canTransition(run.getStatus(), PipelineStatus.RENDERING)) {
            orchestrationService.transitionStatus(
                    run.getId(),
                    PipelineStatus.RENDERING,
                    "MEDIA_RENDER",
                    "Claimed by worker " + workerId + " (attempt " + saved.getAttempt() + ")"
            );
        }

        String videoUploadUrl = objectStoragePort
                .generatePresignedUploadUrl(saved.getOutputAssetKey(), "video/mp4")
                .orElse(null);
        String thumbnailUploadUrl = objectStoragePort
                .generatePresignedUploadUrl(saved.getThumbnailAssetKey(), "image/jpeg")
                .orElse(null);

        return Optional.of(new WorkerJobAssignment(
                saved.getId(),
                saved.getPipelineRunId(),
                saved.getJobType(),
                saved.getPayloadJson(),
                saved.getOutputAssetKey(),
                videoUploadUrl,
                saved.getThumbnailAssetKey(),
                thumbnailUploadUrl,
                saved.getAttempt()
        ));
    }

    @Transactional
    public void heartbeat(UUID jobId, String workerId) {
        WorkerJob job = getJob(jobId);
        if (job.getStatus() != WorkerJobStatus.CLAIMED && job.getStatus() != WorkerJobStatus.RUNNING) {
            throw new IllegalStateException("Cannot heartbeat job in status " + job.getStatus());
        }
        job.setStatus(WorkerJobStatus.RUNNING);
        job.setWorkerId(workerId);
        job.setHeartbeatAt(Instant.now());
        workerJobRepository.save(job);
    }

    @Transactional
    public void completeJob(UUID jobId, WorkerJobCompleteRequest request) {
        WorkerJob job = getJob(jobId);
        if (job.getStatus() == WorkerJobStatus.COMPLETED) {
            return;
        }

        job.setStatus(WorkerJobStatus.COMPLETED);
        job.setCompletedAt(Instant.now());
        job.setErrorMessage(null);
        workerJobRepository.save(job);

        MediaAsset video = new MediaAsset();
        video.setPipelineRunId(job.getPipelineRunId());
        video.setAssetType(MediaAssetType.VIDEO);
        video.setStorageKey(job.getOutputAssetKey());
        video.setContentType("video/mp4");
        video.setSizeBytes(request != null ? request.videoSizeBytes() : null);
        video.setDurationSeconds(request != null ? request.durationSeconds() : null);
        mediaAssetRepository.save(video);

        if (job.getThumbnailAssetKey() != null) {
            MediaAsset thumb = new MediaAsset();
            thumb.setPipelineRunId(job.getPipelineRunId());
            thumb.setAssetType(MediaAssetType.THUMBNAIL);
            thumb.setStorageKey(job.getThumbnailAssetKey());
            thumb.setContentType("image/jpeg");
            thumb.setSizeBytes(request != null ? request.thumbnailSizeBytes() : null);
            mediaAssetRepository.save(thumb);
        }

        PipelineRun run = orchestrationService.getEntity(job.getPipelineRunId());
        PipelineStatus nextStatus = run.isAutoApprove()
                ? PipelineStatus.READY_TO_PUBLISH
                : PipelineStatus.AWAITING_APPROVAL;
        orchestrationService.transitionStatus(
                run.getId(),
                nextStatus,
                "MEDIA_COMPLETE",
                "Rendered media uploaded (" + job.getOutputAssetKey() + ")"
        );
    }

    @Transactional
    public void failJob(UUID jobId, WorkerJobFailRequest request) {
        WorkerJob job = getJob(jobId);
        boolean retryable = request.retryable() == null || Boolean.TRUE.equals(request.retryable());

        if (retryable && job.getAttempt() < job.getMaxAttempts()) {
            job.setStatus(WorkerJobStatus.PENDING);
            job.setWorkerId(null);
            job.setErrorMessage(request.errorMessage());
            workerJobRepository.save(job);

            PipelineRun run = orchestrationService.getEntity(job.getPipelineRunId());
            if (stateMachine.canTransition(run.getStatus(), PipelineStatus.AWAITING_MEDIA)) {
                orchestrationService.transitionStatus(
                        run.getId(),
                        PipelineStatus.AWAITING_MEDIA,
                        "MEDIA_RETRY",
                        "Requeued after worker error: " + request.errorMessage()
                );
            }
            return;
        }

        job.setStatus(WorkerJobStatus.FAILED);
        job.setErrorMessage(request.errorMessage());
        job.setCompletedAt(Instant.now());
        workerJobRepository.save(job);

        PipelineRun run = orchestrationService.getEntity(job.getPipelineRunId());
        run.setErrorMessage(request.errorMessage());
        pipelineRunRepository.save(run);
        orchestrationService.transitionStatus(
                run.getId(),
                PipelineStatus.FAILED,
                "MEDIA_FAILED",
                request.errorMessage()
        );
    }

    private WorkerJob getJob(UUID jobId) {
        return workerJobRepository.findById(jobId)
                .orElseThrow(() -> new ResourceNotFoundException("WorkerJob not found: " + jobId));
    }

    private String defaultPayload(PipelineRun run) {
        int width = run.getAspectRatio().getWidth();
        int height = run.getAspectRatio().getHeight();
        String ratio = run.getAspectRatio().getLabel();
        if (run.getStoryboardJson() != null && !run.getStoryboardJson().isBlank()) {
            return "{\"aspectRatio\":\"" + ratio + "\",\"width\":" + width + ",\"height\":" + height
                    + ",\"storyboard\":" + run.getStoryboardJson() + "}";
        }
        String escapedPrompt = run.getTopicPrompt().replace("\"", "\\\"");
        return "{\"topicPrompt\":\"" + escapedPrompt + "\",\"aspectRatio\":\"" + ratio
                + "\",\"width\":" + width + ",\"height\":" + height + "}";
    }
}
