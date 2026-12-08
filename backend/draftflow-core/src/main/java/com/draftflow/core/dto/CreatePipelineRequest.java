package com.draftflow.core.dto;

import com.draftflow.core.model.AspectRatio;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreatePipelineRequest(
        @NotBlank(message = "topicPrompt is required")
        @Size(max = 2000, message = "topicPrompt must be under 2000 characters")
        String topicPrompt,

        @NotBlank(message = "niche is required")
        @Size(max = 120, message = "niche must be under 120 characters")
        String niche,

        AspectRatio aspectRatio,

        Boolean autoApprove,

        Boolean startImmediately
) {}
