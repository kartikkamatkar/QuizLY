package com.quizly.aiservice.service;

import com.quizly.aiservice.client.AttemptServiceClient;
import com.quizly.aiservice.client.QuizServiceClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.stereotype.Service;

import java.util.*;

@Service
public class AnalyticsService {

    private static final Logger log = LoggerFactory.getLogger(AnalyticsService.class);

    private final AttemptServiceClient attemptServiceClient;
    private final QuizServiceClient quizServiceClient;
    private final ChatModel chatModel;

    public AnalyticsService(AttemptServiceClient attemptServiceClient,
                            QuizServiceClient quizServiceClient,
                            ChatModel chatModel) {
        this.attemptServiceClient = attemptServiceClient;
        this.quizServiceClient = quizServiceClient;
        this.chatModel = chatModel;
    }

    public Map<String, Object> getWeakTopicsAndRecommendations(Long userId, String xUserId, String xUserRole) {
        List<Map<String, Object>> attempts = attemptServiceClient.getAttemptsByUserId(userId, xUserId, xUserRole);

        if (attempts == null || attempts.isEmpty()) {
            return Map.of(
                    "userId", userId,
                    "totalAttemptsCount", 0,
                    "weakTopics", List.of(),
                    "recommendations", "No quiz attempts recorded yet. Attempt a quiz to generate personalized recommendations!"
            );
        }

        // Cache questions per quizId to avoid N+1 Feign calls across multiple attempts
        Map<Long, List<Map<String, Object>>> quizQuestionsCache = new HashMap<>();
        Map<String, List<Double>> topicScores = new HashMap<>();

        for (Map<String, Object> attempt : attempts) {
            Number scoreNum = attempt.get("score") instanceof Number n ? n : null;
            Number totalQuestionsNum = attempt.get("totalQuestions") instanceof Number n ? n : null;
            Number quizIdNum = attempt.get("quizId") instanceof Number n ? n : null;

            if (scoreNum == null || totalQuestionsNum == null || quizIdNum == null || totalQuestionsNum.doubleValue() <= 0) {
                continue;
            }

            double quizPercentage = (scoreNum.doubleValue() / totalQuestionsNum.doubleValue()) * 100.0;
            Long quizId = quizIdNum.longValue();

            List<Map<String, Object>> questions = quizQuestionsCache.computeIfAbsent(quizId, id -> {
                try {
                    List<Map<String, Object>> fetched = quizServiceClient.getQuizQuestions(id);
                    return fetched != null ? fetched : List.of();
                } catch (Exception e) {
                    log.warn("Could not resolve questions for quizId={}: {}", id, e.getMessage());
                    return List.of();
                }
            });

            // Count each distinct topic once per quiz attempt to avoid skewing by question count
            Set<String> seenTopics = new HashSet<>();
            for (Map<String, Object> question : questions) {
                Object rawTopic = question.get("topic");
                if (rawTopic instanceof String topic && !topic.trim().isEmpty()) {
                    seenTopics.add(topic.trim());
                }
            }
            for (String topic : seenTopics) {
                topicScores.computeIfAbsent(topic, k -> new ArrayList<>()).add(quizPercentage);
            }
        }

        List<Map<String, Object>> weakTopics = new ArrayList<>();
        List<String> weakTopicNames = new ArrayList<>();

        for (Map.Entry<String, List<Double>> entry : topicScores.entrySet()) {
            String topic = entry.getKey();
            List<Double> scores = entry.getValue();
            double average = scores.stream().mapToDouble(Double::doubleValue).average().orElse(100.0);

            if (average < 65.0) {
                weakTopics.add(Map.of(
                        "topic", topic,
                        "averageScore", Math.round(average * 100.0) / 100.0,
                        "attemptCount", scores.size()
                ));
                weakTopicNames.add(topic);
            }
        }

        if (weakTopics.isEmpty()) {
            return Map.of(
                    "userId", userId,
                    "totalAttemptsCount", attempts.size(),
                    "weakTopics", List.of(),
                    "recommendations", "Splendid work! You've maintained high scores across all tested topics. Push yourself further by trying harder quizzes!"
            );
        }

        String weakTopicsStr = String.join(", ", weakTopicNames);
        String promptText = """
                A student is using QuizLY, an enterprise quiz platform.
                Their performance has dropped (below 65%%) on these specific topics: %s.

                Generate a structured, actionable study advice outline (under 150 words) with:
                1. Core concepts they should review for these topics.
                2. Practical coding exercises or experiments.
                3. A word of encouragement.
                """.formatted(weakTopicsStr);

        ChatResponse response = chatModel.call(new Prompt(promptText));
        String recommendations = (response != null && response.getResult() != null
                && response.getResult().getOutput() != null
                && response.getResult().getOutput().getText() != null)
                ? response.getResult().getOutput().getText()
                : "Focus on revising: " + weakTopicsStr;

        return Map.of(
                "userId", userId,
                "totalAttemptsCount", attempts.size(),
                "weakTopics", weakTopics,
                "recommendations", recommendations
        );
    }
}
