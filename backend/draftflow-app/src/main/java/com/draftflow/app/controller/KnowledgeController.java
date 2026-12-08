package com.draftflow.app.controller;

import com.draftflow.rag.KnowledgeDocumentRequest;
import com.draftflow.rag.KnowledgeMatch;
import com.draftflow.rag.RagService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/knowledge")
public class KnowledgeController {

    private final RagService ragService;

    public KnowledgeController(RagService ragService) {
        this.ragService = ragService;
    }

    @PostMapping("/documents")
    public ResponseEntity<Map<String, Object>> ingest(@Valid @RequestBody IngestDocumentBody body) {
        int chunks = ragService.ingest(new KnowledgeDocumentRequest(
                body.title(),
                body.content(),
                body.category() != null && !body.category().isBlank() ? body.category() : "general",
                body.sourceUrl(),
                body.metadata()
        ));
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of(
                "chunksIngested", chunks,
                "title", body.title()
        ));
    }

    @GetMapping("/search")
    public List<KnowledgeMatch> search(
            @RequestParam("q") String query,
            @RequestParam(defaultValue = "5") int topK,
            @RequestParam(required = false) String category
    ) {
        return ragService.search(query, Math.min(20, Math.max(1, topK)), category);
    }

    public record IngestDocumentBody(
            @NotBlank(message = "title is required") String title,
            @NotBlank(message = "content is required") String content,
            String category,
            String sourceUrl,
            Map<String, Object> metadata
    ) {}
}
