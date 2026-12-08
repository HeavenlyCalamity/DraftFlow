package com.draftflow.app.controller;

import com.draftflow.agents.AgentProperties;
import com.draftflow.agents.AiProviderRouter;
import com.draftflow.core.port.ObjectStoragePort;
import com.draftflow.rag.PgVectorRagService;
import com.draftflow.rag.RagService;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/providers")
public class ProviderStatusController {

    private final AgentProperties agentProperties;
    private final AiProviderRouter providerRouter;
    private final RagService ragService;
    private final ObjectStoragePort objectStoragePort;

    public ProviderStatusController(
            AgentProperties agentProperties,
            AiProviderRouter providerRouter,
            RagService ragService,
            ObjectStoragePort objectStoragePort
    ) {
        this.agentProperties = agentProperties;
        this.providerRouter = providerRouter;
        this.ragService = ragService;
        this.objectStoragePort = objectStoragePort;
    }

    @GetMapping("/status")
    public Map<String, Object> status() {
        return Map.of(
                "geminiConfigured", StringUtils.hasText(agentProperties.getGemini().getApiKey()),
                "nvidiaConfigured", StringUtils.hasText(agentProperties.getNvidia().getApiKey()),
                "anyAiProviderReady", providerRouter.isAnyProviderAvailable(),
                "pgvectorRagActive", ragService instanceof PgVectorRagService,
                "storageConfigured", objectStoragePort.isConfigured(),
                "geminiModel", agentProperties.getGemini().getModel(),
                "nvidiaModel", agentProperties.getNvidia().getModel()
        );
    }
}
