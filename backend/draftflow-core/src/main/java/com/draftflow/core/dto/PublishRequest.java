package com.draftflow.core.dto;

import com.draftflow.core.model.PlatformType;
import jakarta.validation.constraints.NotNull;

public record PublishRequest(
        @NotNull(message = "platform is required")
        PlatformType platform,
        Boolean dryRun,
        String metadataJson
) {}
