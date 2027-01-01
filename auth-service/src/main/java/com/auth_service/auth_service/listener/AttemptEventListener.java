package com.auth_service.auth_service.listener;

import com.auth_service.auth_service.service.GamificationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import java.util.Map;

@Component
public class AttemptEventListener {

    private static final Logger log = LoggerFactory.getLogger(AttemptEventListener.class);

    private final GamificationService gamificationService;

    public AttemptEventListener(GamificationService gamificationService) {
        this.gamificationService = gamificationService;
    }

    @KafkaListener(topics = "quiz-attempted", groupId = "quizly-auth-group")
    public void handleQuizAttempted(Map<String, Object> event) {
        if (event == null) {
            log.warn("Received null quiz-attempted event");
            return;
        }
        log.info("Received quiz-attempted event: {}", event);

        Long userId = toLong(event.get("userId"));
        Integer score = toInteger(event.get("score"));
        Integer totalQuestions = toInteger(event.get("totalQuestions"));

        if (userId == null || score == null || totalQuestions == null) {
            log.warn("Skipping malformed quiz-attempted event missing required fields: {}", event);
            return;
        }

        gamificationService.processAttemptCompleted(userId, score, totalQuestions);
    }

    private Long toLong(Object value) {
        if (value instanceof Number n) {
            return n.longValue();
        }
        if (value instanceof String s) {
            try {
                return Long.parseLong(s.trim());
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return null;
    }

    private Integer toInteger(Object value) {
        if (value instanceof Number n) {
            return n.intValue();
        }
        if (value instanceof String s) {
            try {
                return Integer.parseInt(s.trim());
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return null;
    }
}
