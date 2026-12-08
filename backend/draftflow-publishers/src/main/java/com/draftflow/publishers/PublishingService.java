package com.draftflow.publishers;

import com.draftflow.core.model.MediaAsset;
import com.draftflow.core.model.MediaAssetType;
import com.draftflow.core.model.PipelineRun;
import com.draftflow.core.model.PipelineStatus;
import com.draftflow.core.model.PlatformType;
import com.draftflow.core.model.PublishRecord;
import com.draftflow.core.model.PublishStatus;
import com.draftflow.core.port.ObjectStoragePort;
import com.draftflow.core.repository.MediaAssetRepository;
import com.draftflow.core.repository.PublishRecordRepository;
import com.draftflow.core.service.PipelineOrchestrationService;
import com.draftflow.core.state.PipelineStateMachine;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class PublishingService {

    private final Map<PlatformType, PublisherAdapter> adapters = new EnumMap<>(PlatformType.class);
    private final PipelineOrchestrationService orchestrationService;
    private final MediaAssetRepository mediaAssetRepository;
    private final PublishRecordRepository publishRecordRepository;
    private final ObjectStoragePort objectStoragePort;
    private final PipelineStateMachine stateMachine;

    public PublishingService(
            List<PublisherAdapter> registeredAdapters,
            PipelineOrchestrationService orchestrationService,
            MediaAssetRepository mediaAssetRepository,
            PublishRecordRepository publishRecordRepository,
            ObjectStoragePort objectStoragePort,
            PipelineStateMachine stateMachine
    ) {
        for (PublisherAdapter adapter : registeredAdapters) {
            this.adapters.put(adapter.supports(), adapter);
        }
        this.orchestrationService = orchestrationService;
        this.mediaAssetRepository = mediaAssetRepository;
        this.publishRecordRepository = publishRecordRepository;
        this.objectStoragePort = objectStoragePort;
        this.stateMachine = stateMachine;
    }

    @Transactional
    public PublishRecord publish(UUID pipelineRunId, PlatformType platform, boolean dryRun, String metadataJson) {
        PipelineRun run = orchestrationService.getEntity(pipelineRunId);
        String videoDownloadUrl = mediaAssetRepository.findByPipelineRunIdOrderByCreatedAtDesc(pipelineRunId)
                .stream()
                .filter(a -> a.getAssetType() == MediaAssetType.VIDEO)
                .findFirst()
                .flatMap(a -> objectStoragePort.isConfigured()
                        ? objectStoragePort.generatePresignedDownloadUrl(a.getStorageKey())
                        : java.util.Optional.of(a.getStorageKey()))
                .orElse(null);

        PublisherAdapter adapter = dryRun
                ? adapters.getOrDefault(PlatformType.DRY_RUN, PlatformDraftExportAdapters.draftAdapterFor(PlatformType.DRY_RUN))
                : adapters.getOrDefault(platform, PlatformDraftExportAdapters.draftAdapterFor(platform));

        PublishResult result = adapter.publish(run, videoDownloadUrl, metadataJson);

        PublishRecord record = new PublishRecord();
        record.setPipelineRunId(pipelineRunId);
        record.setPlatform(dryRun ? platform : result.platform());
        record.setStatus(result.status());
        record.setMetadataJson(result.metadataJson());
        record.setExternalPostId(result.externalPostId());
        record.setExternalUrl(result.externalUrl());
        PublishRecord saved = publishRecordRepository.save(record);

        if (result.status() == PublishStatus.PUBLISHED
                && stateMachine.canTransition(run.getStatus(), PipelineStatus.PUBLISHED)) {
            orchestrationService.transitionStatus(
                    pipelineRunId, PipelineStatus.PUBLISHED, "PUBLISH", "Published to " + platform);
        } else {
            orchestrationService.recordStage(
                    pipelineRunId, "EXPORT_" + platform.name(), "COMPLETED", "Exported package for " + platform);
        }
        return saved;
    }

    @Transactional(readOnly = true)
    public List<PublishRecord> listRecords(UUID pipelineRunId) {
        orchestrationService.getEntity(pipelineRunId);
        return publishRecordRepository.findByPipelineRunIdOrderByCreatedAtDesc(pipelineRunId);
    }
}
