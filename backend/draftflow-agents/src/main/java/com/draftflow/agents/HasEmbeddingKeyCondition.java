package com.draftflow.agents;

import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.core.type.AnnotatedTypeMetadata;
import org.springframework.util.StringUtils;

/**
 * Matches when at least one AI provider key (NVIDIA NIM or Gemini) is configured.
 */
public class HasEmbeddingKeyCondition implements Condition {

    @Override
    public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
        String nvidiaKey = context.getEnvironment().getProperty("draftflow.agents.nvidia.api-key");
        String geminiKey = context.getEnvironment().getProperty("draftflow.agents.gemini.api-key");
        return StringUtils.hasText(nvidiaKey) || StringUtils.hasText(geminiKey);
    }
}
