package com.draftflow.core.dto;

import com.draftflow.core.model.WorkerJobType;

import java.util.UUID;

public record WorkerJobAssignment(
        UUID jobId,
        UUID pipelineRunId,
        WorkerJobType jobType,
        String payloadJson,
        String videoStorageKey,
        String videoUploadUrl,
        String thumbnailStorageKey,
        String thumbnailUploadUrl,
        int attempt
) {}
