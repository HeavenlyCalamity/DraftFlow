package com.draftflow.core.dto;

import java.util.List;

public record VideoStoryboard(
        String title,
        String hook,
        String callToAction,
        String musicMood,
        String narrationLanguage,
        String voice,
        List<SceneSpec> scenes
) {
    public VideoStoryboard(String title, String hook, String callToAction, String musicMood, List<SceneSpec> scenes) {
        this(title, hook, callToAction, musicMood, "Hindi", null, scenes);
    }
}
