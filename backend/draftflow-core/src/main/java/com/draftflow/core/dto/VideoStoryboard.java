package com.draftflow.core.dto;

import java.util.List;

public record VideoStoryboard(
        String title,
        String hook,
        String callToAction,
        String musicMood,
        List<SceneSpec> scenes
) {}
