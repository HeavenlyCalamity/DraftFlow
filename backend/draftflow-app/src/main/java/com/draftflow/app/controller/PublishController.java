package com.draftflow.app.controller;

import com.draftflow.agents.PlatformMetadataAgent;
import com.draftflow.core.dto.PlatformMetadata;
import com.draftflow.core.dto.PublishRequest;
import com.draftflow.core.dto.TopicBrief;
import com.draftflow.core.dto.VideoStoryboard;
import com.draftflow.core.model.PipelineRun;
import com.draftflow.core.model.PlatformType;
import com.draftflow.core.model.PublishRecord;
import com.draftflow.core.service.PipelineOrchestrationService;
import com.draftflow.publishers.PublishingService;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/pipelines/{id}")
public class PublishController {

    private final PipelineOrchestrationService orchestrationService;
    private final PlatformMetadataAgent metadataAgent;
    private final PublishingService publishingService;
    private final ObjectMapper objectMapper;

    public PublishController(
            PipelineOrchestrationService orchestrationService,
            PlatformMetadataAgent metadataAgent,
            PublishingService publishingService,
            ObjectMapper objectMapper
    ) {
        this.orchestrationService = orchestrationService;
        this.metadataAgent = metadataAgent;
        this.publishingService = publishingService;
        this.objectMapper = objectMapper;
    }

    @PostMapping("/metadata")
    public PlatformMetadata generateMetadata(
            @PathVariable UUID id,
            @RequestParam(defaultValue = "YOUTUBE") PlatformType platform
    ) {
        PipelineRun run = orchestrationService.getEntity(id);
        TopicBrief brief = readJson(run.getResearchBriefJson(), TopicBrief.class);
        VideoStoryboard storyboard = readJson(run.getStoryboardJson(), VideoStoryboard.class);
        return metadataAgent.generate(brief, storyboard, platform);
    }

    @PostMapping("/publish")
    public ResponseEntity<PublishRecord> publish(
            @PathVariable UUID id,
            @Valid @RequestBody PublishRequest request
    ) {
        boolean dryRun = request.dryRun() == null || Boolean.TRUE.equals(request.dryRun());
        PublishRecord record = publishingService.publish(
                id,
                request.platform(),
                dryRun,
                request.metadataJson()
        );
        return ResponseEntity.ok(record);
    }

    @GetMapping("/publish-records")
    public List<PublishRecord> listPublishRecords(@PathVariable UUID id) {
        return publishingService.listRecords(id);
    }

    private <T> T readJson(String raw, Class<T> clazz) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readValue(raw, clazz);
        } catch (Exception ex) {
            return null;
        }
    }
}
