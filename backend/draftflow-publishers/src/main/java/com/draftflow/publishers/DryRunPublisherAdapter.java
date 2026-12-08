package com.draftflow.publishers;

import com.draftflow.core.model.PipelineRun;
import com.draftflow.core.model.PlatformType;
import com.draftflow.core.model.PublishStatus;
import org.springframework.stereotype.Component;

@Component
public class DryRunPublisherAdapter implements PublisherAdapter {

    @Override
    public PlatformType supports() {
        return PlatformType.DRY_RUN;
    }

    @Override
    public PublishResult publish(PipelineRun run, String videoDownloadUrl) {
        String title = run.getTopicPrompt().replace("\"", "\\\"");
        String metadataJson = "{\"title\":\"" + title + "\",\"niche\":\"" + run.getNiche() + "\"}";
        return new PublishResult(
                PlatformType.DRY_RUN,
                PublishStatus.DRY_RUN_EXPORTED,
                "dryrun-" + run.getId(),
                videoDownloadUrl,
                metadataJson
        );
    }
}
