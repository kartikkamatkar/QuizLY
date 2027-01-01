package com.quizly.aiservice.controller;

import com.quizly.aiservice.dto.ChatRequest;
import com.quizly.aiservice.dto.ExplanationRequest;
import com.quizly.aiservice.dto.LearningPathRequest;
import com.quizly.aiservice.service.AiExplanationService;
import com.quizly.aiservice.service.AiLearningAssistantService;
import com.quizly.aiservice.service.AnalyticsService;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/ai")
public class AiAssistantController {

    private static final Logger log = LoggerFactory.getLogger(AiAssistantController.class);

    private final AiExplanationService explanationService;
    private final AiLearningAssistantService learningAssistantService;
    private final AnalyticsService analyticsService;

    public AiAssistantController(AiExplanationService explanationService,
                                 AiLearningAssistantService learningAssistantService,
                                 AnalyticsService analyticsService) {
        this.explanationService = explanationService;
        this.learningAssistantService = learningAssistantService;
        this.analyticsService = analyticsService;
    }

    @PostMapping("/explain")
    public ResponseEntity<?> explainAnswer(
            @Valid @RequestBody ExplanationRequest request,
            @RequestHeader(value = "X-User-Id", required = false) String xUserId) {
        if (xUserId == null || xUserId.isEmpty()) {
            throw new SecurityException("Unauthorized: Missing user identification header");
        }
        try {
            String explanation = explanationService.explainAnswer(request);
            return ResponseEntity.ok(Map.of("explanation", explanation));
        } catch (Exception e) {
            log.error("Explanation generation failed", e);
            return ResponseEntity.status(500).body("Explanation generation failed");
        }
    }

    @PostMapping("/chat")
    public ResponseEntity<?> askAssistant(@RequestBody ChatRequest request) {
        if (request == null || request.getMessage() == null || request.getMessage().isBlank()) {
            return ResponseEntity.badRequest().body("Message must not be empty");
        }
        try {
            String response = learningAssistantService.askAssistant(request.getUserId(), request.getMessage());
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("userId", request.getUserId());
            result.put("response", response);
            return ResponseEntity.ok(result);
        } catch (Exception e) {
            log.error("Assistant query failed", e);
            return ResponseEntity.status(500).body("Assistant query failed");
        }
    }

    @PostMapping("/learning-path")
    public ResponseEntity<?> generateLearningPath(@RequestBody LearningPathRequest request) {
        if (request == null || request.getTopicInterest() == null || request.getTopicInterest().isBlank()) {
            return ResponseEntity.badRequest().body("topicInterest must not be empty");
        }
        try {
            String timeline = learningAssistantService.generateLearningPath(
                    request.getUserId(), request.getTopicInterest());
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("userId", request.getUserId());
            result.put("topicInterest", request.getTopicInterest());
            result.put("learningPath", timeline);
            return ResponseEntity.ok(result);
        } catch (Exception e) {
            log.error("Failed to generate learning path", e);
            return ResponseEntity.status(500).body("Failed to generate learning path");
        }
    }

    @GetMapping("/analytics/recommendations/{userId}")
    public ResponseEntity<?> getRecommendations(
            @PathVariable Long userId,
            @RequestHeader(value = "X-User-Id", required = false) String xUserId,
            @RequestHeader(value = "X-User-Role", required = false) String xUserRole) {
        if (xUserId == null || xUserId.isEmpty()) {
            throw new SecurityException("Unauthorized: Missing user identification header");
        }
        Long headerUserId = Long.valueOf(xUserId);
        boolean isAdmin = "ADMIN".equalsIgnoreCase(xUserRole);
        if (!headerUserId.equals(userId) && !isAdmin) {
            throw new SecurityException("Unauthorized: Access denied to user recommendations (BOLA)");
        }
        try {
            return ResponseEntity.ok(
                    analyticsService.getWeakTopicsAndRecommendations(userId, xUserId, xUserRole));
        } catch (Exception e) {
            log.error("Failed to compute recommendations for userId={}", userId, e);
            return ResponseEntity.status(500).body("Failed to compute recommendations");
        }
    }
}
