package com.draftflow.core.dto;

public record WorkerJobCompleteRequest(
        Long videoSizeBytes,
        Double durationSeconds,
        Long thumbnailSizeBytes
) {}
