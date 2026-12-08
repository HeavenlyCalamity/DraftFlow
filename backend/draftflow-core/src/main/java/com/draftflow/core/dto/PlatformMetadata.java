package com.draftflow.core.dto;

import com.draftflow.core.model.PlatformType;

import java.util.List;

public record PlatformMetadata(
        PlatformType platform,
        String title,
        String description,
        List<String> hashtags,
        String thumbnailHook,
        String pinnedComment
) {}
