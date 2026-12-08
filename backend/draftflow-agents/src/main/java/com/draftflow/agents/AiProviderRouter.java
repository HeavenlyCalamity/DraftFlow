package com.draftflow.agents;

import com.fasterxml.jackson.databind.JsonNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.document.Document;
import org.springframework.ai.document.MetadataMode;
import org.springframework.ai.embedding.AbstractEmbeddingModel;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.openai.OpenAiEmbeddingModel;
import org.springframework.ai.openai.OpenAiEmbeddingOptions;
import org.springframework.ai.openai.api.OpenAiApi;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

@Configuration
@EnableConfigurationProperties(AgentProperties.class)
public class AiProviderRouter {

    private static final Logger log = LoggerFactory.getLogger(AiProviderRouter.class);

    public enum Provider {
        GEMINI,
        NVIDIA
    }

    private final AgentProperties properties;
    private final ChatClient geminiClient;
    private final ChatClient nvidiaClient;

    public AiProviderRouter(AgentProperties properties) {
        this.properties = properties;
        this.geminiClient = buildChatClient(
                properties.getGemini().getApiKey(),
                properties.getGemini().getOpenAiBaseUrl(),
                properties.getGemini().getModel()
        );
        this.nvidiaClient = buildChatClient(
                properties.getNvidia().getApiKey(),
                properties.getNvidia().getBaseUrl(),
                properties.getNvidia().getModel()
        );
    }

    @Bean
    @Conditional(HasEmbeddingKeyCondition.class)
    public EmbeddingModel embeddingModel() {
        if (StringUtils.hasText(properties.getGemini().getApiKey())) {
            OpenAiApi geminiApi = openAiApi(
                    properties.getGemini().getOpenAiBaseUrl(),
                    properties.getGemini().getApiKey()
            );
            OpenAiEmbeddingOptions options = OpenAiEmbeddingOptions.builder()
                    .model(properties.getGemini().getEmbeddingModel())
                    .dimensions(properties.getEmbeddingDimensions())
                    .encodingFormat("float")
                    .build();
            log.info("Initialized Gemini EmbeddingModel ({}, dims={})",
                    properties.getGemini().getEmbeddingModel(), properties.getEmbeddingDimensions());
            return new OpenAiEmbeddingModel(geminiApi, MetadataMode.EMBED, options);
        }

        log.info("Initialized NVIDIA NIM EmbeddingModel ({}, dims={})",
                properties.getNvidia().getEmbeddingModel(), properties.getEmbeddingDimensions());
        return new NvidiaNimEmbeddingModel(
                properties.getNvidia().getBaseUrl(),
                properties.getNvidia().getApiKey(),
                properties.getNvidia().getEmbeddingModel(),
                properties.getEmbeddingDimensions()
        );
    }

    public boolean isAnyProviderAvailable() {
        return geminiClient != null || nvidiaClient != null;
    }

    public <T> T callWithFallback(Provider preferred, Function<ChatClient, T> action) {
        List<Provider> order = preferred == Provider.GEMINI
                ? List.of(Provider.GEMINI, Provider.NVIDIA)
                : List.of(Provider.NVIDIA, Provider.GEMINI);

        RuntimeException lastError = null;
        for (Provider provider : order) {
            ChatClient client = clientFor(provider);
            if (client == null) {
                continue;
            }
            try {
                return action.apply(client);
            } catch (RuntimeException ex) {
                log.warn("Provider {} failed: {}", provider, ex.getMessage());
                lastError = ex;
            }
        }
        if (lastError != null) {
            throw lastError;
        }
        throw new IllegalStateException(
                "No AI provider configured. Set GEMINI_API_KEY or NVIDIA_API_KEY.");
    }

    private ChatClient clientFor(Provider provider) {
        return provider == Provider.GEMINI ? geminiClient : nvidiaClient;
    }

    private ChatClient buildChatClient(String apiKey, String baseUrl, String model) {
        if (!StringUtils.hasText(apiKey) || !StringUtils.hasText(baseUrl)) {
            return null;
        }
        OpenAiApi api = openAiApi(baseUrl, apiKey);
        OpenAiChatOptions.Builder optionsBuilder = OpenAiChatOptions.builder()
                .model(model)
                .temperature(model != null && model.toLowerCase().contains("nemotron") ? 0.2 : 0.4);
        if (model != null && model.toLowerCase().contains("nemotron")) {
            optionsBuilder.extraBody(Map.of("chat_template_kwargs", Map.of("enable_thinking", false)));
        }
        OpenAiChatModel chatModel = OpenAiChatModel.builder()
                .openAiApi(api)
                .defaultOptions(optionsBuilder.build())
                .build();
        return ChatClient.create(chatModel);
    }

    private OpenAiApi openAiApi(String baseUrl, String apiKey) {
        String normalizedBase = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        return OpenAiApi.builder()
                .baseUrl(normalizedBase)
                .apiKey(apiKey)
                .completionsPath("/chat/completions")
                .embeddingsPath("/embeddings")
                .build();
    }

    /**
     * NVIDIA NIM embedding models (such as nvidia/llama-nemotron-embed-1b-v2) require
     * an explicit input_type field alongside the standard OpenAI embeddings payload.
     */
    static final class NvidiaNimEmbeddingModel extends AbstractEmbeddingModel {

        private final RestClient restClient;
        private final String embeddingsUrl;
        private final String apiKey;
        private final String model;
        private final int dimensions;

        NvidiaNimEmbeddingModel(String baseUrl, String apiKey, String model, int dimensions) {
            String normalized = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
            this.embeddingsUrl = normalized + "/embeddings";
            this.apiKey = apiKey;
            this.model = model;
            this.dimensions = dimensions;
            this.restClient = RestClient.builder().build();
        }

        @Override
        public float[] embed(Document document) {
            EmbeddingResponse resp = call(new EmbeddingRequest(List.of(document.getText()), null));
            return resp.getResults().get(0).getOutput();
        }

        @Override
        public EmbeddingResponse call(EmbeddingRequest request) {
            Map<String, Object> body = Map.of(
                    "input", request.getInstructions(),
                    "model", model,
                    "input_type", "passage",
                    "encoding_format", "float",
                    "dimensions", dimensions,
                    "truncate", "END"
            );
            JsonNode json = restClient.post()
                    .uri(embeddingsUrl)
                    .header("Authorization", "Bearer " + apiKey)
                    .body(body)
                    .retrieve()
                    .body(JsonNode.class);

            List<Embedding> embeddings = new ArrayList<>();
            if (json != null && json.path("data").isArray()) {
                for (JsonNode item : json.path("data")) {
                    JsonNode vecNode = item.path("embedding");
                    float[] vec = new float[vecNode.size()];
                    for (int i = 0; i < vecNode.size(); i++) {
                        vec[i] = (float) vecNode.get(i).asDouble();
                    }
                    embeddings.add(new Embedding(vec, item.path("index").asInt(embeddings.size())));
                }
            }
            return new EmbeddingResponse(embeddings);
        }
    }
}
