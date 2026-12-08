package com.draftflow.publishers;

import com.draftflow.core.model.PipelineRun;
import com.draftflow.core.model.PlatformType;
import com.draftflow.core.model.PublishStatus;
import org.springframework.stereotype.Component;

/**
 * Generates platform-ready export bundles for YouTube, Instagram, TikTok, and X
 * (safe dry-run/draft mode by default when OAuth tokens are not configured).
 */
@Component
public class PlatformDraftExportAdapters {

    public static PublisherAdapter draftAdapterFor(PlatformType platform) {
        return new PublisherAdapter() {
            @Override
            public PlatformType supports() {
                return platform;
            }

            @Override
            public PublishResult publish(PipelineRun run, String videoDownloadUrl, String metadataJson) {
                String meta = (metadataJson != null && !metadataJson.isBlank())
                        ? metadataJson
                        : "{\"platform\":\"" + platform.name() + "\",\"niche\":\"" + run.getNiche() + "\"}";
                return new PublishResult(
                        platform,
                        PublishStatus.DRY_RUN_EXPORTED,
                        platform.name().toLowerCase() + "-draft-" + run.getId(),
                        videoDownloadUrl,
                        meta
                );
            }
        };
    }
}
