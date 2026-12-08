package com.draftflow.app;

import org.junit.jupiter.api.Test;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = {
        "draftflow.agents.nvidia.api-key=test-nvidia-key",
        "draftflow.rag.pgvector-enabled=true"
})
class PgVectorActivationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired(required = false)
    private EmbeddingModel embeddingModel;

    @MockitoBean
    private VectorStore vectorStore;

    @Test
    void embeddingModelAndPgVectorRagActivateWhenKeysConfigured() throws Exception {
        assertThat(embeddingModel).isNotNull();

        mockMvc.perform(get("/api/providers/status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nvidiaConfigured").value(true))
                .andExpect(jsonPath("$.pgvectorRagActive").value(true));
    }
}
