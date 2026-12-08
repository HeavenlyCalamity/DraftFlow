package com.draftflow.agents;

import org.junit.jupiter.api.Test;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.openai.OpenAiEmbeddingModel;

import static org.assertj.core.api.Assertions.assertThat;

class AiProviderRouterTest {

    @Test
    void prefersGeminiEmbeddingModelWhenBothKeysPresent() {
        AgentProperties props = new AgentProperties();
        props.getGemini().setApiKey("gem-key");
        props.getNvidia().setApiKey("nv-key");

        AiProviderRouter router = new AiProviderRouter(props);
        EmbeddingModel model = router.embeddingModel();

        assertThat(model).isInstanceOf(OpenAiEmbeddingModel.class);
        assertThat(router.isAnyProviderAvailable()).isTrue();
    }

    @Test
    void usesNvidiaNemotronEmbeddingModelWhenOnlyNvidiaKeyPresent() {
        AgentProperties props = new AgentProperties();
        props.getNvidia().setApiKey("nv-key");

        AiProviderRouter router = new AiProviderRouter(props);
        EmbeddingModel model = router.embeddingModel();

        assertThat(model).isInstanceOf(AiProviderRouter.NvidiaNimEmbeddingModel.class);
        assertThat(props.getNvidia().getModel()).isEqualTo("nvidia/nemotron-3-ultra-550b-a55b");
    }
}
