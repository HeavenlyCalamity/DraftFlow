package com.draftflow.agents;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "draftflow.agents")
public class AgentProperties {

    private GeminiConfig gemini = new GeminiConfig();
    private NvidiaConfig nvidia = new NvidiaConfig();
    private CriticConfig critic = new CriticConfig();
    private int embeddingDimensions = 1024;

    public GeminiConfig getGemini() { return gemini; }
    public void setGemini(GeminiConfig gemini) { this.gemini = gemini; }

    public NvidiaConfig getNvidia() { return nvidia; }
    public void setNvidia(NvidiaConfig nvidia) { this.nvidia = nvidia; }

    public CriticConfig getCritic() { return critic; }
    public void setCritic(CriticConfig critic) { this.critic = critic; }

    public int getEmbeddingDimensions() { return embeddingDimensions; }
    public void setEmbeddingDimensions(int embeddingDimensions) { this.embeddingDimensions = embeddingDimensions; }

    public static class GeminiConfig {
        private String apiKey;
        private String baseUrl = "https://generativelanguage.googleapis.com/v1beta";
        private String openAiBaseUrl = "https://generativelanguage.googleapis.com/v1beta/openai";
        private String model = "gemini-3.5-flash-lite";
        private String embeddingModel = "gemini-embedding-001";
        private boolean searchGroundingEnabled = true;

        public String getApiKey() { return apiKey; }
        public void setApiKey(String apiKey) { this.apiKey = apiKey; }

        public String getBaseUrl() { return baseUrl; }
        public void setBaseUrl(String baseUrl) { this.baseUrl = baseUrl; }

        public String getOpenAiBaseUrl() { return openAiBaseUrl; }
        public void setOpenAiBaseUrl(String openAiBaseUrl) { this.openAiBaseUrl = openAiBaseUrl; }

        public String getModel() { return model; }
        public void setModel(String model) { this.model = model; }

        public String getEmbeddingModel() { return embeddingModel; }
        public void setEmbeddingModel(String embeddingModel) { this.embeddingModel = embeddingModel; }

        public boolean isSearchGroundingEnabled() { return searchGroundingEnabled; }
        public void setSearchGroundingEnabled(boolean searchGroundingEnabled) { this.searchGroundingEnabled = searchGroundingEnabled; }
    }

    public static class NvidiaConfig {
        private String apiKey;
        private String baseUrl = "https://integrate.api.nvidia.com/v1";
        private String model = "nvidia/nemotron-3-ultra-550b-a55b";
        private String embeddingModel = "nvidia/llama-nemotron-embed-1b-v2";

        public String getApiKey() { return apiKey; }
        public void setApiKey(String apiKey) { this.apiKey = apiKey; }

        public String getBaseUrl() { return baseUrl; }
        public void setBaseUrl(String baseUrl) { this.baseUrl = baseUrl; }

        public String getModel() { return model; }
        public void setModel(String model) { this.model = model; }

        public String getEmbeddingModel() { return embeddingModel; }
        public void setEmbeddingModel(String embeddingModel) { this.embeddingModel = embeddingModel; }
    }

    public static class CriticConfig {
        private int minPassingScore = 75;
        private int maxRevisions = 2;

        public int getMinPassingScore() { return minPassingScore; }
        public void setMinPassingScore(int minPassingScore) { this.minPassingScore = minPassingScore; }

        public int getMaxRevisions() { return maxRevisions; }
        public void setMaxRevisions(int maxRevisions) { this.maxRevisions = maxRevisions; }
    }
}
