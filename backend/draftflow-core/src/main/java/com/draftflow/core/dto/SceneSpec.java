package com.draftflow.core.dto;

public record SceneSpec(
        int sceneNumber,
        String narration,
        String visualPrompt,
        String motionPrompt,
        String cameraCue,
        double targetDurationSeconds
) {
    public SceneSpec(int sceneNumber, String narration, String visualPrompt, String cameraCue, double targetDurationSeconds) {
        this(sceneNumber, narration, visualPrompt, null, cameraCue, targetDurationSeconds);
    }
}
