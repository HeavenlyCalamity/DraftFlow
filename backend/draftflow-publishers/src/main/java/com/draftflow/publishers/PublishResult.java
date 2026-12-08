package com.draftflow.publishers;

import com.draftflow.core.model.PlatformType;
import com.draftflow.core.model.PublishStatus;

public record PublishResult(
        PlatformType platform,
        PublishStatus status,
        String externalPostId,
        String externalUrl,
        String metadataJson
) {}
