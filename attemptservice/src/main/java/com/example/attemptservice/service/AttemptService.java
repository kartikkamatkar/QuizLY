package com.example.attemptservice.service;

import com.example.attemptservice.dto.AttemptRequest;
import com.example.attemptservice.dto.AttemptResponse;
import com.example.attemptservice.dto.DashboardResponse;
import com.example.attemptservice.dto.LeaderboardResponse;
import com.example.attemptservice.entity.QuizAttempt;
import com.example.attemptservice.repository.QuizAttemptRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.stream.Collectors;

@Service
public class AttemptService {

    private static final Logger log = LoggerFactory.getLogger(AttemptService.class);
    private static final int LEADERBOARD_LIMIT = 10;
    private static final String TOPIC_QUIZ_ATTEMPTED = "quiz-attempted";

    private final QuizAttemptRepository attemptRepository;
    private final LeaderboardCacheService leaderboardCacheService;
    private final KafkaTemplate<String, Object> kafkaTemplate;

    public AttemptService(QuizAttemptRepository attemptRepository,
                          LeaderboardCacheService leaderboardCacheService,
                          KafkaTemplate<String, Object> kafkaTemplate) {
        this.attemptRepository = attemptRepository;
        this.leaderboardCacheService = leaderboardCacheService;
        this.kafkaTemplate = kafkaTemplate;
    }

    public AttemptResponse saveAttempt(AttemptRequest request) {
        if (request.getTotalQuestions() == null || request.getTotalQuestions() <= 0) {
            throw new IllegalArgumentException("totalQuestions must be greater than 0");
        }
        if (request.getScore() == null || request.getScore() < 0 || request.getScore() > request.getTotalQuestions()) {
            throw new IllegalArgumentException("score must be between 0 and totalQuestions");
        }

        QuizAttempt attempt = new QuizAttempt();
        attempt.setUserId(request.getUserId());
        attempt.setQuizId(request.getQuizId());
        attempt.setScore(request.getScore());
        attempt.setTotalQuestions(request.getTotalQuestions());
        attempt.setSubmittedAt(LocalDateTime.now());

        QuizAttempt savedAttempt = attemptRepository.save(attempt);

        // Update Redis leaderboard cache only if already initialized (avoids partial-cache poisoning)
        try {
            if (leaderboardCacheService.hasLeaderboard()) {
                leaderboardCacheService.incrementScore(savedAttempt.getUserId(), savedAttempt.getScore().longValue());
            }
        } catch (Exception e) {
            log.warn("Could not update leaderboard cache: {}", e.getMessage());
        }

        AttemptResponse response = mapToResponse(savedAttempt);

        // Publish asynchronously to Kafka and log async failures via CompletableFuture callback
        if (response.getUserId() != null) {
            kafkaTemplate.send(TOPIC_QUIZ_ATTEMPTED, response.getUserId().toString(), response)
                    .whenComplete((result, ex) -> {
                        if (ex != null) {
                            log.error("Failed to publish quiz-attempted event for userId={}: {}",
                                    response.getUserId(), ex.getMessage());
                        }
                    });
        }

        return response;
    }

    public AttemptResponse getAttemptById(Long id) {
        QuizAttempt attempt = attemptRepository.findById(id)
                .orElseThrow(() -> new NoSuchElementException("Attempt not found"));
        return mapToResponse(attempt);
    }

    public List<AttemptResponse> getAttemptsByUserId(Long userId) {
        return attemptRepository.findByUserId(userId)
                .stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    public List<AttemptResponse> getAllAttempts() {
        return attemptRepository.findAll()
                .stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    public void deleteAttempt(Long id) {
        QuizAttempt attempt = attemptRepository.findById(id)
                .orElseThrow(() -> new NoSuchElementException("Attempt not found"));
        attemptRepository.delete(attempt);

        // Invalidate Redis leaderboard so deleted scores cannot stay cached
        try {
            leaderboardCacheService.clearLeaderboard();
        } catch (Exception e) {
            log.warn("Could not clear leaderboard cache after deletion: {}", e.getMessage());
        }
    }

    public List<LeaderboardResponse> getLeaderboard() {
        try {
            if (leaderboardCacheService.hasLeaderboard()) {
                return leaderboardCacheService.getTopLeaderboard(LEADERBOARD_LIMIT);
            }
        } catch (Exception e) {
            log.warn("Leaderboard cache lookup failed, falling back to DB: {}", e.getMessage());
        }

        List<LeaderboardResponse> dbLeaderboard = attemptRepository.getLeaderboard()
                .stream()
                .filter(result -> result[0] != null && result[1] != null)
                .map(result -> {
                    LeaderboardResponse response = new LeaderboardResponse();
                    response.setUserId(((Number) result[0]).longValue());
                    response.setTotalScore(((Number) result[1]).longValue());
                    return response;
                })
                .toList();

        // Prime cache using absolute ZADD (never increment, so priming is idempotent)
        try {
            leaderboardCacheService.clearLeaderboard();
            for (LeaderboardResponse entry : dbLeaderboard) {
                leaderboardCacheService.setScore(entry.getUserId(), entry.getTotalScore());
            }
        } catch (Exception e) {
            log.warn("Could not prime leaderboard cache: {}", e.getMessage());
        }

        return dbLeaderboard.stream().limit(LEADERBOARD_LIMIT).toList();
    }

    public DashboardResponse getDashboard(Long userId) {
        List<QuizAttempt> attempts = attemptRepository.findByUserId(userId);
        DashboardResponse response = new DashboardResponse();
        response.setTotalAttempts((long) attempts.size());
        response.setHighestScore(attempts.stream()
                .map(QuizAttempt::getScore)
                .filter(java.util.Objects::nonNull)
                .mapToInt(Integer::intValue)
                .max()
                .orElse(0));
        response.setAverageScore(attempts.stream()
                .map(QuizAttempt::getScore)
                .filter(java.util.Objects::nonNull)
                .mapToInt(Integer::intValue)
                .average()
                .orElse(0));
        return response;
    }

    private AttemptResponse mapToResponse(QuizAttempt attempt) {
        AttemptResponse response = new AttemptResponse();
        response.setId(attempt.getId());
        response.setUserId(attempt.getUserId());
        response.setQuizId(attempt.getQuizId());
        response.setScore(attempt.getScore());
        response.setTotalQuestions(attempt.getTotalQuestions());
        response.setSubmittedAt(attempt.getSubmittedAt());
        return response;
    }
}
