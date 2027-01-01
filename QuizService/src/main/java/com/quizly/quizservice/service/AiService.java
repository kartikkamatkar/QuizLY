package com.quizly.quizservice.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.quizly.quizservice.dto.QuestionRequest;
import com.quizly.quizservice.enums.Category;
import com.quizly.quizservice.enums.Difficulty;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

@Service
public class AiService {

    private final ChatModel chatModel;
    private final ObjectMapper objectMapper;

    public AiService(ChatModel chatModel, ObjectMapper objectMapper) {
        this.chatModel = chatModel;
        this.objectMapper = objectMapper;
    }

    public List<QuestionRequest> generateQuestions(String topic, String category, String difficulty, int count) {
        // Validate enums BEFORE spending an LLM call
        Category parsedCategory = Category.valueOf(category.trim().toUpperCase());
        Difficulty parsedDifficulty = Difficulty.valueOf(difficulty.trim().toUpperCase());
        int safeCount = Math.max(1, Math.min(count, 25));

        String systemText = """
                You are an expert quiz question generator.
                Generate %d quiz questions about the topic '%s' in the category '%s' at a '%s' difficulty.
                Format the response as a JSON array where each object has these exact keys:
                - question (the question text)
                - optionA (first option)
                - optionB (second option)
                - optionC (third option)
                - optionD (fourth option)
                - correctAnswer (MUST match the EXACT value of one of the options)
                - topic (topic name)

                Do not include markdown tags like ```json in the output. Just return raw JSON.
                """.formatted(safeCount, topic, parsedCategory.name(), parsedDifficulty.name());

        String response = extractText(chatModel.call(new Prompt(systemText)));

        try {
            int start = response.indexOf("[");
            int end = response.lastIndexOf("]");
            if (start == -1 || end == -1 || end <= start) {
                throw new IllegalStateException("AI response did not contain a valid JSON array");
            }
            String json = response.substring(start, end + 1);
            List<Map<String, Object>> rawList = objectMapper.readValue(json, new TypeReference<>() {});
            return rawList.stream().map(map -> {
                QuestionRequest req = new QuestionRequest();
                req.setQuestion(asString(map.get("question")));
                req.setOptionA(asString(map.get("optionA")));
                req.setOptionB(asString(map.get("optionB")));
                req.setOptionC(asString(map.get("optionC")));
                req.setOptionD(asString(map.get("optionD")));
                req.setCorrectAnswer(asString(map.get("correctAnswer")));
                req.setTopic(asString(map.get("topic")));
                req.setCategory(parsedCategory);
                req.setDifficulty(parsedDifficulty);
                return req;
            }).toList();
        } catch (Exception e) {
            throw new IllegalStateException("Failed to generate questions using AI", e);
        }
    }

    public String explainAnswer(String question, String correctAnswer, String options) {
        String systemText = """
                Explain why the correct answer to the question '%s' is '%s'.
                The options were: %s.
                Provide a clear, brief, and educational explanation suitable for software engineers.
                """.formatted(question, correctAnswer, options);
        return extractText(chatModel.call(new Prompt(systemText)));
    }

    private String extractText(ChatResponse response) {
        if (response == null || response.getResult() == null
                || response.getResult().getOutput() == null
                || response.getResult().getOutput().getText() == null) {
            throw new IllegalStateException("AI model returned an empty response");
        }
        return response.getResult().getOutput().getText();
    }

    private String asString(Object value) {
        return value != null ? String.valueOf(value) : "";
    }
}
