package com.draftflow.rag;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "draftflow.rag")
public class RagProperties {

    private boolean pgvectorEnabled = false;
    private int dimensions = 1024;
    private int chunkSize = 450;
    private int minChunkSizeChars = 150;
    private int minChunkLengthToEmbed = 20;
    private int maxNumChunks = 200;
    private double duplicateTopicThreshold = 0.88;

    public boolean isPgvectorEnabled() { return pgvectorEnabled; }
    public void setPgvectorEnabled(boolean pgvectorEnabled) { this.pgvectorEnabled = pgvectorEnabled; }

    public int getDimensions() { return dimensions; }
    public void setDimensions(int dimensions) { this.dimensions = dimensions; }

    public int getChunkSize() { return chunkSize; }
    public void setChunkSize(int chunkSize) { this.chunkSize = chunkSize; }

    public int getMinChunkSizeChars() { return minChunkSizeChars; }
    public void setMinChunkSizeChars(int minChunkSizeChars) { this.minChunkSizeChars = minChunkSizeChars; }

    public int getMinChunkLengthToEmbed() { return minChunkLengthToEmbed; }
    public void setMinChunkLengthToEmbed(int minChunkLengthToEmbed) { this.minChunkLengthToEmbed = minChunkLengthToEmbed; }

    public int getMaxNumChunks() { return maxNumChunks; }
    public void setMaxNumChunks(int maxNumChunks) { this.maxNumChunks = maxNumChunks; }

    public double getDuplicateTopicThreshold() { return duplicateTopicThreshold; }
    public void setDuplicateTopicThreshold(double duplicateTopicThreshold) { this.duplicateTopicThreshold = duplicateTopicThreshold; }
}
