package com.example.attemptservice.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public class AttemptRequest {

    @NotNull(message = "userId is required")
    private Long userId;

    @NotNull(message = "quizId is required")
    private Long quizId;

    @NotNull(message = "score is required")
    @Min(value = 0, message = "score must not be negative")
    private Integer score;

    @NotNull(message = "totalQuestions is required")
    @Min(value = 1, message = "totalQuestions must be at least 1")
    private Integer totalQuestions;

    public Long getUserId() {
        return userId;
    }

    public void setUserId(Long userId) {
        this.userId = userId;
    }

    public Long getQuizId() {
        return quizId;
    }

    public void setQuizId(Long quizId) {
        this.quizId = quizId;
    }

    public Integer getScore() {
        return score;
    }

    public void setScore(Integer score) {
        this.score = score;
    }

    public Integer getTotalQuestions() {
        return totalQuestions;
    }

    public void setTotalQuestions(Integer totalQuestions) {
        this.totalQuestions = totalQuestions;
    }
}
