package com.draftflow.agents;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.document.MetadataMode;
import org.springframework.ai.embedding.EmbeddingModel;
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

import java.util.List;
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
        if (StringUtils.hasText(properties.getNvidia().getApiKey())) {
            OpenAiApi nvidiaApi = openAiApi(
                    properties.getNvidia().getBaseUrl(),
                    properties.getNvidia().getApiKey()
            );
            OpenAiEmbeddingOptions options = OpenAiEmbeddingOptions.builder()
                    .model(properties.getNvidia().getEmbeddingModel())
                    .encodingFormat("float")
                    .build();
            log.info("Initialized NVIDIA NIM EmbeddingModel ({})", properties.getNvidia().getEmbeddingModel());
            return new OpenAiEmbeddingModel(nvidiaApi, MetadataMode.EMBED, options);
        }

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
        OpenAiChatOptions options = OpenAiChatOptions.builder()
                .model(model)
                .temperature(0.4)
                .build();
        OpenAiChatModel chatModel = OpenAiChatModel.builder()
                .openAiApi(api)
                .defaultOptions(options)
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
}
