package com.draftflow.core.dto;

public record SceneSpec(
        int sceneNumber,
        String narration,
        String visualPrompt,
        String cameraCue,
        double targetDurationSeconds
) {}
