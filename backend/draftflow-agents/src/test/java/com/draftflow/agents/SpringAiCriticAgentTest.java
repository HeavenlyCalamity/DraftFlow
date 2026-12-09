package com.draftflow.agents;

import com.draftflow.core.dto.SceneSpec;
import com.draftflow.core.dto.TopicBrief;
import com.draftflow.core.dto.VideoStoryboard;
import com.draftflow.rag.RagService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SpringAiCriticAgentTest {

    @Test
    void includesSceneMotionPromptWhenEvaluatingStoryboard() {
        StructuredAgentCaller caller = mock(StructuredAgentCaller.class);
        AgentProperties properties = new AgentProperties();
        RagService ragService = mock(RagService.class);
        when(ragService.formatContext(anyString(), eq(5), eq("brand_voice"))).thenReturn("");
        when(caller.callStructured(
                eq(AiProviderRouter.Provider.GEMINI),
                anyString(),
                anyString(),
                eq(CriticAgent.CritiqueResult.class)
        )).thenReturn(new CriticAgent.CritiqueResult(90, true, ""));

        TopicBrief brief = new TopicBrief("Topic", "Angle", "Audience", List.of(), List.of());
        SceneSpec scene = new SceneSpec(
                1,
                "The character enters the room.",
                "A colorful illustrated room",
                "The character walks through the doorway as the curtains sway.",
                "Stable wide shot",
                5.0
        );
        VideoStoryboard storyboard = new VideoStoryboard(
                "Title",
                "Hook",
                "CTA",
                "Style",
                List.of(scene)
        );

        SpringAiCriticAgent agent = new SpringAiCriticAgent(caller, properties, ragService);
        agent.evaluate(brief, storyboard);

        ArgumentCaptor<String> prompt = ArgumentCaptor.forClass(String.class);
        verify(caller).callStructured(
                eq(AiProviderRouter.Provider.GEMINI),
                anyString(),
                prompt.capture(),
                eq(CriticAgent.CritiqueResult.class)
        );
        assertTrue(prompt.getValue().contains(
                "Motion: The character walks through the doorway as the curtains sway."));
    }
}
