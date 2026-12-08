package com.draftflow.agents;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.ai.converter.BeanOutputConverter;
import org.springframework.stereotype.Component;

@Component
public class StructuredAgentCaller {

    private final AiProviderRouter providerRouter;
    private final ObjectMapper objectMapper;

    public StructuredAgentCaller(AiProviderRouter providerRouter, ObjectMapper objectMapper) {
        this.providerRouter = providerRouter;
        this.objectMapper = objectMapper;
    }

    public <T> T callStructured(
            AiProviderRouter.Provider preferredProvider,
            String systemPrompt,
            String userPrompt,
            Class<T> targetType
    ) {
        BeanOutputConverter<T> converter = new BeanOutputConverter<>(targetType, objectMapper);
        String finalUserPrompt = userPrompt + "\n\n" + converter.getFormat();

        String rawContent = providerRouter.callWithFallback(preferredProvider, client ->
                client.prompt()
                        .system(systemPrompt)
                        .user(finalUserPrompt)
                        .call()
                        .content()
        );

        String cleaned = rawContent == null ? "" : rawContent.replaceAll("(?s)<think>.*?</think>", "").trim();
        T parsed = converter.convert(cleaned);
        if (parsed == null) {
            throw new IllegalStateException("AI provider returned empty structured response for " + targetType.getSimpleName());
        }
        return parsed;
    }
}
