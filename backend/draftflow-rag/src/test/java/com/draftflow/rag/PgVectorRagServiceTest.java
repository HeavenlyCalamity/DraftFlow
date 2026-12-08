package com.draftflow.rag;

import org.junit.jupiter.api.Test;
import org.springframework.ai.document.Document;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PgVectorRagServiceTest {

    @Test
    void ingestsAndFormatsRetrievedContext() {
        VectorStore vectorStore = mock(VectorStore.class);
        TokenTextSplitter splitter = new TokenTextSplitter(80, 20, 10, 50, true);
        PgVectorRagService service = new PgVectorRagService(vectorStore, splitter);

        AtomicReference<List<Document>> captured = new AtomicReference<>();
        org.mockito.Mockito.doAnswer(inv -> {
            captured.set(inv.getArgument(0));
            return null;
        }).when(vectorStore).add(any());

        int count = service.ingest(new KnowledgeDocumentRequest(
                "Brand Hook Playbook",
                "Always start with a bold contrarian claim in the first 3 seconds. Keep sentences punchy.",
                "brand_voice",
                "https://example.com/playbook",
                Map.of("author", "editor")
        ));

        assertThat(count).isEqualTo(1);
        assertThat(captured.get()).hasSize(1);
        assertThat(captured.get().get(0).getMetadata())
                .containsEntry("category", "brand_voice")
                .containsEntry("title", "Brand Hook Playbook")
                .containsEntry("chunkIndex", 0);

        when(vectorStore.similaritySearch(any(SearchRequest.class)))
                .thenReturn(List.of(new Document("Open strong in 3 seconds.", Map.of("title", "Brand Hook Playbook"))));

        String formatted = service.formatContext("hook style", 3, "brand_voice");
        assertThat(formatted).contains("[1] Brand Hook Playbook:").contains("Open strong in 3 seconds.");

        assertThat(service.isTopicRecentlyCovered("AI video tools", 0.88)).isTrue();
        service.recordCoveredTopic("run-123", "AI Video", "Overview of tools", "Tech");
        verify(vectorStore, org.mockito.Mockito.times(2)).add(any());
    }
}
