package com.quizly.aiservice.service;

import com.quizly.aiservice.dto.ExplanationRequest;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.stereotype.Service;

@Service
public class AiExplanationService {

    private final ChatModel chatModel;

    public AiExplanationService(ChatModel chatModel) {
        this.chatModel = chatModel;
    }

    public String explainAnswer(ExplanationRequest request) {
        String promptText = """
                Explain why the correct answer to the question '%s' is '%s'.
                Options:
                A: %s
                B: %s
                C: %s
                D: %s

                Provide a clear, brief, and educational explanation suitable for software engineers.
                """.formatted(
                request.getQuestion(),
                request.getCorrectAnswer(),
                request.getOptionA(),
                request.getOptionB(),
                request.getOptionC(),
                request.getOptionD()
        );

        ChatResponse response = chatModel.call(new Prompt(promptText));
        if (response == null || response.getResult() == null
                || response.getResult().getOutput() == null
                || response.getResult().getOutput().getText() == null) {
            throw new IllegalStateException("AI model returned an empty explanation");
        }
        return response.getResult().getOutput().getText();
    }
}
