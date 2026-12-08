package com.draftflow.rag;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.pgvector.PgVectorStore;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

@Configuration
@EnableConfigurationProperties(RagProperties.class)
public class PgVectorConfig {

    private static final Logger log = LoggerFactory.getLogger(PgVectorConfig.class);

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
    public RagService ragService(
            ObjectProvider<VectorStore> existingVectorStore,
            ObjectProvider<JdbcTemplate> jdbcTemplateProvider,
            ObjectProvider<EmbeddingModel> embeddingModelProvider,
            TokenTextSplitter textSplitter,
            RagProperties properties
    ) {
        VectorStore vectorStore = existingVectorStore.getIfAvailable();
        if (vectorStore != null) {
            log.info("PgVectorRagService activated using existing VectorStore bean");
            return new PgVectorRagService(vectorStore, textSplitter);
        }

        if (!properties.isPgvectorEnabled()) {
            log.info("PgVector RAG disabled (draftflow.rag.pgvector-enabled=false); using NoOpRagService");
            return new NoOpRagService();
        }

        JdbcTemplate jdbcTemplate = jdbcTemplateProvider.getIfAvailable();
        EmbeddingModel embeddingModel = embeddingModelProvider.getIfAvailable();
        if (jdbcTemplate == null || embeddingModel == null) {
            log.warn("PgVector RAG skipped (jdbcTemplate={}, embeddingModel={}); using NoOpRagService",
                    jdbcTemplate != null, embeddingModel != null);
            return new NoOpRagService();
        }

        PgVectorStore pgVectorStore = PgVectorStore.builder(jdbcTemplate, embeddingModel)
                .dimensions(properties.getDimensions())
                .distanceType(PgVectorStore.PgDistanceType.COSINE_DISTANCE)
                .indexType(PgVectorStore.PgIndexType.HNSW)
                .initializeSchema(true)
                .build();
        try {
            pgVectorStore.afterPropertiesSet();
            log.info("PgVectorRagService activated (dimensions={})", properties.getDimensions());
            return new PgVectorRagService(pgVectorStore, textSplitter);
        } catch (Exception ex) {
            log.error("Failed to initialize PgVectorStore schema ({}); falling back to NoOpRagService", ex.getMessage(), ex);
            return new NoOpRagService();
        }
    }
}
