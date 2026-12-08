package com.draftflow.core.dto;

import jakarta.validation.constraints.NotBlank;

public record WorkerJobFailRequest(
        @NotBlank(message = "errorMessage is required")
        String errorMessage,
        Boolean retryable
) {}
