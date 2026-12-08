package com.draftflow.core.dto;

import jakarta.validation.constraints.NotBlank;

public record WorkerClaimRequest(
        @NotBlank(message = "workerId is required")
        String workerId
) {}
