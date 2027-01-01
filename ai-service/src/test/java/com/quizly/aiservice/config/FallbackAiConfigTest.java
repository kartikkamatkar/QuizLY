package com.quizly.aiservice.config;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;

import static org.junit.jupiter.api.Assertions.*;

class FallbackAiConfigTest {

    private final FallbackAiConfig config = new FallbackAiConfig();

    @Test
    void mockChatModelReturnsRealChatResponseForQuizJson() {
        ChatModel model = config.chatModel();
        ChatResponse response = model.call(new Prompt("Return a JSON array with exact keys"));

        assertNotNull(response);
        assertNotNull(response.getResult());
        assertNotNull(response.getResult().getOutput().getText());
        assertTrue(response.getResult().getOutput().getText().contains("\"question\""));
    }

    @Test
    void mockChatModelHandlesDifficultyIntentBeforeGenericQuestion() {
        ChatModel model = config.chatModel();
        ChatResponse response = model.call(new Prompt("Evaluate its difficulty for this question. Output only one word."));

        assertEquals("MEDIUM", response.getResult().getOutput().getText());
    }

    @Test
    void mockChatModelHandlesLearningPathIntent() {
        ChatModel model = config.chatModel();
        ChatResponse response = model.call(new Prompt("Generate a 4-week learning path curriculum"));

        assertTrue(response.getResult().getOutput().getText().contains("Learning Path"));
    }
}
