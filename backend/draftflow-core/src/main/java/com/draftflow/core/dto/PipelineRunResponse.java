package com.draftflow.core.dto;

import com.draftflow.core.model.AspectRatio;
import com.draftflow.core.model.MediaAsset;
import com.draftflow.core.model.PipelineRun;
import com.draftflow.core.model.PipelineStatus;
import com.draftflow.core.model.StageExecution;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record PipelineRunResponse(
        UUID id,
        String topicPrompt,
        String niche,
        AspectRatio aspectRatio,
        PipelineStatus status,
        boolean autoApprove,
        String researchBriefJson,
        String storyboardJson,
        Integer criticScore,
        String criticFeedback,
        String errorMessage,
        String previewVideoUrl,
        String previewThumbnailUrl,
        List<StageExecution> stages,
        List<MediaAsset> assets,
        Instant createdAt,
        Instant updatedAt
) {
    public static PipelineRunResponse from(
            PipelineRun run,
            List<StageExecution> stages,
            List<MediaAsset> assets,
            String previewVideoUrl,
            String previewThumbnailUrl
    ) {
        return new PipelineRunResponse(
                run.getId(),
                run.getTopicPrompt(),
                run.getNiche(),
                run.getAspectRatio(),
                run.getStatus(),
                run.isAutoApprove(),
                run.getResearchBriefJson(),
                run.getStoryboardJson(),
                run.getCriticScore(),
                run.getCriticFeedback(),
                run.getErrorMessage(),
                previewVideoUrl,
                previewThumbnailUrl,
                stages,
                assets,
                run.getCreatedAt(),
                run.getUpdatedAt()
        );
    }
}
