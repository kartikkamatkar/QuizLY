package com.quizly.aiservice.controller;

import com.quizly.aiservice.dto.AiQuizRequest;
import com.quizly.aiservice.dto.QuestionDto;
import com.quizly.aiservice.service.AiQuizGeneratorService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/ai/quiz")
public class AiQuizController {

    private static final Logger log = LoggerFactory.getLogger(AiQuizController.class);

    private final AiQuizGeneratorService quizGeneratorService;

    public AiQuizController(AiQuizGeneratorService quizGeneratorService) {
        this.quizGeneratorService = quizGeneratorService;
    }

    @PostMapping("/generate")
    public ResponseEntity<?> generateQuiz(@RequestBody AiQuizRequest request) {
        if (request == null || request.getTopic() == null || request.getTopic().isBlank()) {
            return ResponseEntity.badRequest().body("Topic must not be empty");
        }
        try {
            int count = request.getQuestionCount() != null ? Math.max(1, Math.min(request.getQuestionCount(), 25)) : 5;
            List<QuestionDto> questions = quizGeneratorService.generateQuiz(
                    request.getTopic(),
                    request.getCategory(),
                    request.getDifficulty(),
                    count
            );
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("title", request.getTitle());
            result.put("topic", request.getTopic());
            result.put("category", request.getCategory());
            result.put("difficulty", request.getDifficulty());
            result.put("questions", questions);
            return ResponseEntity.ok(result);
        } catch (Exception e) {
            log.error("Quiz generation failed", e);
            return ResponseEntity.status(500).body("Quiz generation failed");
        }
    }

    @PostMapping("/generate-from-pdf")
    public ResponseEntity<?> generateFromPdf(
            @RequestParam("file") MultipartFile file,
            @RequestParam("title") String title,
            @RequestParam("topic") String topic,
            @RequestParam("category") String category,
            @RequestParam("difficulty") String difficulty,
            @RequestParam(value = "questionCount", defaultValue = "5") int questionCount) {

        if (file == null || file.isEmpty()) {
            return ResponseEntity.badRequest().body("PDF file is empty.");
        }
        String contentType = file.getContentType();
        String filename = file.getOriginalFilename();
        boolean isPdf = (contentType != null && contentType.equalsIgnoreCase("application/pdf"))
                || (filename != null && filename.toLowerCase().endsWith(".pdf"));
        if (!isPdf) {
            return ResponseEntity.badRequest().body("Only PDF files are supported.");
        }

        try {
            int safeCount = Math.max(1, Math.min(questionCount, 25));
            List<QuestionDto> questions = quizGeneratorService.generateQuizFromPdf(
                    file.getBytes(), topic, category, difficulty, safeCount);
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("title", title);
            result.put("topic", topic);
            result.put("category", category);
            result.put("difficulty", difficulty);
            result.put("questions", questions);
            return ResponseEntity.ok(result);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        } catch (Exception e) {
            log.error("Failed to generate quiz from PDF", e);
            return ResponseEntity.status(500).body("Failed to generate quiz from PDF");
        }
    }

    @PostMapping("/evaluate-difficulty")
    public ResponseEntity<?> evaluateDifficulty(@RequestBody Map<String, String> body) {
        String question = body != null ? body.get("question") : null;
        String options = body != null ? body.get("options") : null;

        if (question == null || question.isBlank() || options == null || options.isBlank()) {
            return ResponseEntity.badRequest().body("Missing question or options parameter");
        }

        try {
            String difficulty = quizGeneratorService.evaluateDifficulty(question, options);
            return ResponseEntity.ok(Map.of(
                    "question", question,
                    "options", options,
                    "difficulty", difficulty
            ));
        } catch (Exception e) {
            log.error("Difficulty evaluation failed", e);
            return ResponseEntity.status(500).body("Difficulty evaluation failed");
        }
    }
}
