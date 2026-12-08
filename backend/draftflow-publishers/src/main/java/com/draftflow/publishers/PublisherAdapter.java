package com.draftflow.publishers;

import com.draftflow.core.model.PipelineRun;
import com.draftflow.core.model.PlatformType;

public interface PublisherAdapter {

    PlatformType supports();

    PublishResult publish(PipelineRun run, String videoDownloadUrl, String metadataJson);
}
