package com.draftflow.rag;

import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.pgvector.PgVectorStore;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

@Configuration
@EnableConfigurationProperties(RagProperties.class)
public class PgVectorConfig {

    @Bean
    public TokenTextSplitter tokenTextSplitter(RagProperties properties) {
        return new TokenTextSplitter(
                properties.getChunkSize(),
                properties.getMinChunkSizeChars(),
                properties.getMinChunkLengthToEmbed(),
                properties.getMaxNumChunks(),
                true
        );
    }

    @Bean
    @ConditionalOnBean({JdbcTemplate.class, EmbeddingModel.class})
    @ConditionalOnMissingBean(VectorStore.class)
    @ConditionalOnProperty(prefix = "draftflow.rag", name = "pgvector-enabled", havingValue = "true")
    public VectorStore pgVectorStore(
            JdbcTemplate jdbcTemplate,
            EmbeddingModel embeddingModel,
            RagProperties properties
    ) {
        return PgVectorStore.builder(jdbcTemplate, embeddingModel)
                .dimensions(properties.getDimensions())
                .distanceType(PgVectorStore.PgDistanceType.COSINE_DISTANCE)
                .indexType(PgVectorStore.PgIndexType.HNSW)
                .initializeSchema(true)
                .build();
    }

    @Bean
    @ConditionalOnBean(VectorStore.class)
    public RagService pgVectorRagService(VectorStore vectorStore, TokenTextSplitter textSplitter) {
        return new PgVectorRagService(vectorStore, textSplitter);
    }

    @Bean
    @ConditionalOnMissingBean(RagService.class)
    public RagService noOpRagService() {
        return new NoOpRagService();
    }
}
