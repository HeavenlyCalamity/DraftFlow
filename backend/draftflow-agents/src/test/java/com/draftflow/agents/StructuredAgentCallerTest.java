package com.draftflow.agents;

import com.draftflow.core.dto.VideoStoryboard;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.ai.converter.BeanOutputConverter;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class StructuredAgentCallerTest {

    @Test
    void retriesOnceWhenModelReturnsInvalidJson() {
        StructuredAgentCaller caller = new StructuredAgentCaller(
                new AiProviderRouter(new AgentProperties()), new ObjectMapper());
        BeanOutputConverter<VideoStoryboard> converter =
                new BeanOutputConverter<>(VideoStoryboard.class, new ObjectMapper());
        List<String> prompts = new ArrayList<>();
        String invalidJson = """
                {"title":"broken
                title","hook":"hook","callToAction":"cta","musicMood":"music","narrationLanguage":"Hindi","voice":"hi-IN-SwaraNeural","scenes":[]}
                """;
        String validJson = """
                {"title":"Fixed title","hook":"hook","callToAction":"cta","musicMood":"music","narrationLanguage":"Hindi","voice":"hi-IN-SwaraNeural","scenes":[]}
                """;

        VideoStoryboard result = caller.convertWithRepair(
                converter,
                "storyboard prompt",
                prompt -> {
                    prompts.add(prompt);
                    return prompts.size() == 1 ? invalidJson : validJson;
                },
                VideoStoryboard.class
        );

        assertThat(result.title()).isEqualTo("Fixed title");
        assertThat(prompts).hasSize(2);
        assertThat(prompts.get(1))
                .contains("REPAIR:", "Escape quotes", "invalid response to repair", invalidJson);
    }
}
