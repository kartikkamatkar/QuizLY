package com.example.attemptservice.service;

import com.example.attemptservice.client.QuizServiceClient;
import com.example.attemptservice.entity.QuizAttempt;
import com.example.attemptservice.repository.QuizAttemptRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.*;

@Service
public class AnalyticsService {

    private static final Logger log = LoggerFactory.getLogger(AnalyticsService.class);

    private final QuizAttemptRepository attemptRepository;
    private final QuizServiceClient quizServiceClient;

    public AnalyticsService(QuizAttemptRepository attemptRepository, QuizServiceClient quizServiceClient) {
        this.attemptRepository = attemptRepository;
        this.quizServiceClient = quizServiceClient;
    }

    public Map<String, Object> getWeakTopicsAndRecommendations(Long userId) {
        List<QuizAttempt> attempts = attemptRepository.findByUserId(userId);

        if (attempts.isEmpty()) {
            return Map.of(
                    "userId", userId,
                    "totalAttemptsCount", 0,
                    "weakTopics", List.of(),
                    "recommendations", List.of("Attempt your first quiz to generate personalized recommendations!")
            );
        }

        // Cache questions per quizId to prevent N+1 Feign calls
        Map<Long, List<Map<String, Object>>> quizQuestionsCache = new HashMap<>();
        Map<String, List<Double>> topicScores = new HashMap<>();

        for (QuizAttempt attempt : attempts) {
            if (attempt.getScore() == null || attempt.getTotalQuestions() == null
                    || attempt.getTotalQuestions() <= 0 || attempt.getQuizId() == null) {
                continue;
            }

            double quizPercentage = ((double) attempt.getScore() / attempt.getTotalQuestions()) * 100.0;
            List<Map<String, Object>> questions = quizQuestionsCache.computeIfAbsent(attempt.getQuizId(), id -> {
                try {
                    List<Map<String, Object>> fetched = quizServiceClient.getQuizQuestions(id);
                    return fetched != null ? fetched : List.of();
                } catch (Exception e) {
                    log.warn("Could not resolve topics for quizId={}: {}", id, e.getMessage());
                    return List.of();
                }
            });

            // Count each topic once per attempt so multi-question topics don't skew averages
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

        List<Map<String, Object>> weakTopicsList = new ArrayList<>();
        List<String> recommendations = new ArrayList<>();

        for (Map.Entry<String, List<Double>> entry : topicScores.entrySet()) {
            String topic = entry.getKey();
            List<Double> scores = entry.getValue();
            double average = scores.stream().mapToDouble(Double::doubleValue).average().orElse(100.0);

            if (average < 65.0) {
                weakTopicsList.add(Map.of(
                        "topic", topic,
                        "averagePercentage", Math.round(average * 100.0) / 100.0,
                        "attemptCount", scores.size()
                ));

                String rec = getRecommendationForTopic(topic);
                if (!recommendations.contains(rec)) {
                    recommendations.add(rec);
                }
            }
        }

        if (recommendations.isEmpty()) {
            recommendations.add("Great job! You are performing well across all topics. Try harder quizzes to keep growing!");
        }

        return Map.of(
                "userId", userId,
                "totalAttemptsCount", attempts.size(),
                "weakTopics", weakTopicsList,
                "recommendations", recommendations
        );
    }

    private String getRecommendationForTopic(String topic) {
        String lower = topic.toLowerCase();
        if (lower.contains("java") || lower.contains("oop")) {
            return "Java Core: Revise Garbage Collection algorithms, Multithreading Concurrency utilities, and Memory Models.";
        } else if (lower.contains("spring") || lower.contains("boot") || lower.contains("aop")) {
            return "Spring Boot: Study Dependency Injection mechanics, Auto-Configuration, and Aspect-Oriented Programming (AOP).";
        } else if (lower.contains("react") || lower.contains("state") || lower.contains("redux")) {
            return "React: Review State hook workflows, virtual DOM diffing, and frontend component lifecycle rendering.";
        } else if (lower.contains("dsa") || lower.contains("tree") || lower.contains("graph") || lower.contains("algorithm")) {
            return "DSA: Practice Tree traversals (DFS/BFS), Graph path-finding, and Dynamic Programming complexity analysis.";
        } else if (lower.contains("sql") || lower.contains("dbms") || lower.contains("query") || lower.contains("index")) {
            return "DBMS: Study database index lookups (B-Trees), query normalization, join execution plans, and transaction isolation levels.";
        }
        return "Topic '" + topic + "': Review the core reference docs, practice coding exercises, and attempt similar quizzes.";
    }
}
