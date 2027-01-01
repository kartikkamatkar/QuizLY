package com.example.attemptservice.service;

import com.example.attemptservice.dto.AttemptRequest;
import com.example.attemptservice.dto.AttemptResponse;
import com.example.attemptservice.entity.QuizAttempt;
import com.example.attemptservice.repository.QuizAttemptRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.core.KafkaTemplate;

import java.util.Optional;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AttemptServiceTest {

    @Mock
    private QuizAttemptRepository attemptRepository;

    @Mock
    private LeaderboardCacheService leaderboardCacheService;

    @Mock
    private KafkaTemplate<String, Object> kafkaTemplate;

    @InjectMocks
    private AttemptService attemptService;

    @Test
    void rejectsScoreGreaterThanTotalQuestions() {
        AttemptRequest request = new AttemptRequest();
        request.setUserId(1L);
        request.setQuizId(2L);
        request.setScore(11);
        request.setTotalQuestions(10);

        assertThrows(IllegalArgumentException.class, () -> attemptService.saveAttempt(request));
        verifyNoInteractions(attemptRepository);
    }

    @Test
    void savesAttemptAndUpdatesLeaderboardWhenInitialized() {
        AttemptRequest request = new AttemptRequest();
        request.setUserId(1L);
        request.setQuizId(2L);
        request.setScore(8);
        request.setTotalQuestions(10);

        QuizAttempt saved = new QuizAttempt();
        saved.setId(55L);
        saved.setUserId(1L);
        saved.setQuizId(2L);
        saved.setScore(8);
        saved.setTotalQuestions(10);

        when(attemptRepository.save(any(QuizAttempt.class))).thenReturn(saved);
        when(leaderboardCacheService.hasLeaderboard()).thenReturn(true);
        when(kafkaTemplate.send(anyString(), anyString(), any()))
                .thenReturn(CompletableFuture.completedFuture(null));

        AttemptResponse response = attemptService.saveAttempt(request);

        assertEquals(55L, response.getId());
        assertEquals(8, response.getScore());
        verify(leaderboardCacheService).incrementScore(1L, 8L);
        verify(kafkaTemplate).send(eq("quiz-attempted"), eq("1"), any(AttemptResponse.class));
    }

    @Test
    void clearsLeaderboardCacheOnDelete() {
        QuizAttempt existing = new QuizAttempt();
        existing.setId(7L);
        when(attemptRepository.findById(7L)).thenReturn(Optional.of(existing));

        attemptService.deleteAttempt(7L);

        verify(attemptRepository).delete(existing);
        verify(leaderboardCacheService).clearLeaderboard();
    }
}
