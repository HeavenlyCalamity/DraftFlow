package com.draftflow.core.model;

public enum AspectRatio {
    PORTRAIT_9_16("9:16", 1080, 1920),
    LANDSCAPE_16_9("16:9", 1920, 1080);

    private final String label;
    private final int width;
    private final int height;

    AspectRatio(String label, int width, int height) {
        this.label = label;
        this.width = width;
        this.height = height;
    }

    public String getLabel() {
        return label;
    }

    public int getWidth() {
        return width;
    }

    public int getHeight() {
        return height;
    }
}
