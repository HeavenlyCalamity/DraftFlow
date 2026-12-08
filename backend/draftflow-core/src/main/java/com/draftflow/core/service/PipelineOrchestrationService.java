package com.draftflow.core.service;

import com.draftflow.core.dto.CreatePipelineRequest;
import com.draftflow.core.dto.PipelineRunResponse;
import com.draftflow.core.model.AspectRatio;
import com.draftflow.core.model.MediaAsset;
import com.draftflow.core.model.MediaAssetType;
import com.draftflow.core.model.PipelineRun;
import com.draftflow.core.model.PipelineStatus;
import com.draftflow.core.model.StageExecution;
import com.draftflow.core.port.ObjectStoragePort;
import com.draftflow.core.repository.MediaAssetRepository;
import com.draftflow.core.repository.PipelineRunRepository;
import com.draftflow.core.repository.StageExecutionRepository;
import com.draftflow.core.state.PipelineStateMachine;
import com.draftflow.core.state.ResourceNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class PipelineOrchestrationService {

    private final PipelineRunRepository pipelineRunRepository;
    private final StageExecutionRepository stageExecutionRepository;
    private final MediaAssetRepository mediaAssetRepository;
    private final PipelineStateMachine stateMachine;
    private final ObjectStoragePort objectStoragePort;

    public PipelineOrchestrationService(
            PipelineRunRepository pipelineRunRepository,
            StageExecutionRepository stageExecutionRepository,
            MediaAssetRepository mediaAssetRepository,
            PipelineStateMachine stateMachine,
            ObjectStoragePort objectStoragePort
    ) {
        this.pipelineRunRepository = pipelineRunRepository;
        this.stageExecutionRepository = stageExecutionRepository;
        this.mediaAssetRepository = mediaAssetRepository;
        this.stateMachine = stateMachine;
        this.objectStoragePort = objectStoragePort;
    }

    @Transactional
    public PipelineRunResponse createRun(CreatePipelineRequest request) {
        PipelineRun run = new PipelineRun();
        run.setTopicPrompt(request.topicPrompt().trim());
        run.setNiche(request.niche().trim());
        run.setAspectRatio(request.aspectRatio() != null ? request.aspectRatio() : AspectRatio.PORTRAIT_9_16);
        run.setAutoApprove(Boolean.TRUE.equals(request.autoApprove()));
        run.setStatus(PipelineStatus.CREATED);

        PipelineRun saved = pipelineRunRepository.save(run);
        recordStage(saved.getId(), "CREATED", "COMPLETED", "Pipeline run initialized");
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<PipelineRunResponse> listRuns() {
        return pipelineRunRepository.findAllByOrderByCreatedAtDesc()
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public PipelineRunResponse getRun(UUID id) {
        PipelineRun run = getEntity(id);
        return toResponse(run);
    }

    @Transactional
    public PipelineRunResponse approveRun(UUID id) {
        PipelineRun run = transitionStatus(id, PipelineStatus.READY_TO_PUBLISH, "APPROVAL", "Approved for publishing");
        return toResponse(run);
    }

    @Transactional
    public PipelineRun transitionStatus(UUID id, PipelineStatus target, String stageName, String summary) {
        return transitionStatus(id, target, stageName, 1, summary);
    }

    @Transactional
    public PipelineRun transitionStatus(UUID id, PipelineStatus target, String stageName, int attempt, String summary) {
        PipelineRun run = getEntity(id);
        PipelineStatus next = stateMachine.transition(run.getStatus(), target);
        run.setStatus(next);
        if (target != PipelineStatus.FAILED) {
            run.setErrorMessage(null);
        }
        PipelineRun saved = pipelineRunRepository.save(run);
        recordStage(saved.getId(), stageName, attempt, target == PipelineStatus.FAILED ? "FAILED" : "COMPLETED", summary);
        return saved;
    }

    @Transactional
    public void saveResearchBrief(UUID id, String researchBriefJson) {
        PipelineRun run = getEntity(id);
        run.setResearchBriefJson(researchBriefJson);
        pipelineRunRepository.save(run);
    }

    @Transactional
    public void saveStoryboard(UUID id, String storyboardJson) {
        PipelineRun run = getEntity(id);
        run.setStoryboardJson(storyboardJson);
        pipelineRunRepository.save(run);
    }

    @Transactional
    public void saveCritique(UUID id, int score, String feedback) {
        PipelineRun run = getEntity(id);
        run.setCriticScore(score);
        run.setCriticFeedback(feedback);
        pipelineRunRepository.save(run);
    }

    @Transactional
    public void markFailed(UUID id, String stageName, String errorMessage) {
        PipelineRun run = getEntity(id);
        if (stateMachine.canTransition(run.getStatus(), PipelineStatus.FAILED)) {
            run.setStatus(PipelineStatus.FAILED);
        }
        run.setErrorMessage(errorMessage);
        pipelineRunRepository.save(run);
        recordStage(run.getId(), stageName, 1, "FAILED", errorMessage);
    }

    @Transactional(readOnly = true)
    public PipelineRun getEntity(UUID id) {
        return pipelineRunRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("PipelineRun not found: " + id));
    }

    public StageExecution recordStage(UUID runId, String stageName, String status, String summary) {
        return recordStage(runId, stageName, 1, status, summary);
    }

    public StageExecution recordStage(UUID runId, String stageName, int attempt, String status, String summary) {
        StageExecution stage = new StageExecution();
        stage.setPipelineRunId(runId);
        stage.setStageName(stageName);
        stage.setAttempt(attempt);
        stage.setStatus(status);
        stage.setSummary(summary);
        stage.setStartedAt(Instant.now());
        stage.setFinishedAt(Instant.now());
        return stageExecutionRepository.save(stage);
    }

    public PipelineRunResponse toResponse(PipelineRun run) {
        List<StageExecution> stages = stageExecutionRepository.findByPipelineRunIdOrderByStartedAtAsc(run.getId());
        List<MediaAsset> assets = mediaAssetRepository.findByPipelineRunIdOrderByCreatedAtDesc(run.getId());

        String videoUrl = resolveAssetDownloadUrl(assets, MediaAssetType.VIDEO);
        String thumbnailUrl = resolveAssetDownloadUrl(assets, MediaAssetType.THUMBNAIL);

        return PipelineRunResponse.from(run, stages, assets, videoUrl, thumbnailUrl);
    }

    private String resolveAssetDownloadUrl(List<MediaAsset> assets, MediaAssetType type) {
        if (!objectStoragePort.isConfigured()) {
            return null;
        }
        return assets.stream()
                .filter(asset -> asset.getAssetType() == type)
                .findFirst()
                .flatMap(asset -> objectStoragePort.generatePresignedDownloadUrl(asset.getStorageKey()))
                .orElse(null);
    }
}
