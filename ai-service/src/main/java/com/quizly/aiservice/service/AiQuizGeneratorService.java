package com.quizly.aiservice.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.quizly.aiservice.dto.QuestionDto;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

@Service
public class AiQuizGeneratorService {

    private static final Logger log = LoggerFactory.getLogger(AiQuizGeneratorService.class);

    private final ChatModel chatModel;
    private final ObjectMapper objectMapper;
    private final VectorStoreService vectorStoreService;

    public AiQuizGeneratorService(ChatModel chatModel,
                                  ObjectMapper objectMapper,
                                  VectorStoreService vectorStoreService) {
        this.chatModel = chatModel;
        this.objectMapper = objectMapper;
        this.vectorStoreService = vectorStoreService;
    }

    public List<QuestionDto> generateQuiz(String topic, String category, String difficulty, int count) {
        int safeCount = Math.max(1, Math.min(count, 25));
        String promptText = """
                You are an expert quiz question generator.
                Generate %d quiz questions about the topic '%s' in the category '%s' at a '%s' difficulty.
                Format the response as a JSON array where each object has these exact keys:
                - question (the question text)
                - optionA (first option)
                - optionB (second option)
                - optionC (third option)
                - optionD (fourth option)
                - correctAnswer (MUST be either optionA, optionB, optionC, or optionD)
                - topic (topic name)

                Do not include markdown tags like ```json in the output. Just return raw JSON.
                """.formatted(safeCount, topic, category, difficulty);

        return callModelAndParse(promptText);
    }

    public List<QuestionDto> generateQuizFromPdf(byte[] pdfBytes,
                                                 String topic,
                                                 String category,
                                                 String difficulty,
                                                 int count) {
        String pdfText;
        try (PDDocument document = Loader.loadPDF(pdfBytes)) {
            PDFTextStripper stripper = new PDFTextStripper();
            pdfText = stripper.getText(document);
        } catch (Exception e) {
            throw new IllegalArgumentException("Failed to extract text from PDF: " + e.getMessage(), e);
        }

        if (pdfText == null || pdfText.trim().isEmpty()) {
            throw new IllegalArgumentException("Extracted PDF content is empty.");
        }

        try {
            String cleanText = pdfText.substring(0, Math.min(pdfText.length(), 4000));
            vectorStoreService.indexText(cleanText, Map.of(
                    "source", "pdf-upload",
                    "topic", topic != null ? topic : "",
                    "category", category != null ? category : ""
            ));
        } catch (Exception ve) {
            log.warn("Could not index PDF text segments to Vector Store: {}", ve.getMessage());
        }

        int safeCount = Math.max(1, Math.min(count, 25));
        String excerpt = pdfText.substring(0, Math.min(pdfText.length(), 6000));
        String promptText = """
                You are an expert quiz question generator.
                Use the following source text parsed from a study document:
                ---
                %s
                ---
                Generate %d quiz questions about the topic '%s' in the category '%s' at a '%s' difficulty, based on the content above.
                Format the response as a JSON array where each object has these exact keys:
                - question (the question text)
                - optionA (first option)
                - optionB (second option)
                - optionC (third option)
                - optionD (fourth option)
                - correctAnswer (MUST be either optionA, optionB, optionC, or optionD)
                - topic (topic name)

                Do not include markdown tags like ```json in the output. Just return raw JSON.
                """.formatted(excerpt, safeCount, topic, category, difficulty);

        return callModelAndParse(promptText);
    }

    public String evaluateDifficulty(String question, String options) {
        String promptText = """
                Analyze the following quiz question and options, and evaluate its difficulty.
                Question: "%s"
                Options: %s
                Output only one word: either EASY, MEDIUM, or HARD.
                """.formatted(question, options);

        ChatResponse response = chatModel.call(new Prompt(promptText));
        String text = extractText(response);
        return text.trim().toUpperCase();
    }

    private List<QuestionDto> callModelAndParse(String promptText) {
        ChatResponse chatResponse = chatModel.call(new Prompt(promptText));
        String response = extractText(chatResponse);

        try {
            int startIndex = response.indexOf("[");
            int endIndex = response.lastIndexOf("]");
            if (startIndex == -1 || endIndex == -1 || endIndex <= startIndex) {
                throw new IllegalStateException("AI response did not contain a valid JSON array");
            }
            String json = response.substring(startIndex, endIndex + 1);
            List<Map<String, Object>> rawList = objectMapper.readValue(json, new TypeReference<>() {});
            return rawList.stream().map(map -> {
                QuestionDto dto = new QuestionDto();
                dto.setQuestion(asString(map.get("question")));
                dto.setOptionA(asString(map.get("optionA")));
                dto.setOptionB(asString(map.get("optionB")));
                dto.setOptionC(asString(map.get("optionC")));
                dto.setOptionD(asString(map.get("optionD")));
                dto.setCorrectAnswer(asString(map.get("correctAnswer")));
                dto.setTopic(asString(map.get("topic")));
                return dto;
            }).toList();
        } catch (Exception e) {
            throw new IllegalStateException("Failed to generate and parse questions using Spring AI", e);
        }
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
