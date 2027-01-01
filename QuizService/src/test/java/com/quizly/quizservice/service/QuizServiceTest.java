package com.quizly.quizservice.service;

import com.quizly.quizservice.client.AttemptClient;
import com.quizly.quizservice.dto.SubmitQuizRequest;
import com.quizly.quizservice.dto.SubmitQuizResponse;
import com.quizly.quizservice.entity.Question;
import com.quizly.quizservice.mapper.QuizMapper;
import com.quizly.quizservice.repository.QuestionRepository;
import com.quizly.quizservice.repository.QuizRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class QuizServiceTest {

    @Mock
    private QuizRepository quizRepository;

    @Mock
    private QuizMapper quizMapper;

    @Mock
    private QuestionRepository questionRepository;

    @Mock
    private AttemptClient attemptClient;

    @InjectMocks
    private QuizService quizService;

    @Test
    void gradesAnswersCaseInsensitivelyAndTrimsWhitespace() {
        Question q1 = new Question();
        q1.setId(1L);
        q1.setCorrectAnswer("optionA");

        Question q2 = new Question();
        q2.setId(2L);
        q2.setCorrectAnswer("OptionB");

        when(quizRepository.existsById(10L)).thenReturn(true);
        when(questionRepository.findByQuizId(10L)).thenReturn(List.of(q1, q2));
        when(attemptClient.saveAttempt(any())).thenReturn("OK");

        SubmitQuizRequest request = new SubmitQuizRequest();
        request.setUserId(99L);
        request.setQuizId(10L);
        request.setAnswers(Map.of(1L, " OPTIONA ", 2L, "optionC"));

        SubmitQuizResponse response = quizService.submitQuiz(request);

        assertEquals(1, response.getScore());
        assertEquals(2, response.getTotalQuestions());
        assertEquals(50.0, response.getPercentage());
        verify(attemptClient).saveAttempt(any());
    }

    @Test
    void throwsNotFoundWhenQuizDoesNotExist() {
        when(quizRepository.existsById(404L)).thenReturn(false);

        SubmitQuizRequest request = new SubmitQuizRequest();
        request.setUserId(1L);
        request.setQuizId(404L);

        assertThrows(NoSuchElementException.class, () -> quizService.submitQuiz(request));
    }

    @Test
    void throwsWhenAnswersMapIsMissingForEmptyQuiz() {
        when(quizRepository.existsById(20L)).thenReturn(true);
        when(questionRepository.findByQuizId(20L)).thenReturn(List.of());

        SubmitQuizRequest request = new SubmitQuizRequest();
        request.setUserId(1L);
        request.setQuizId(20L);

        assertThrows(IllegalStateException.class, () -> quizService.submitQuiz(request));
    }
}
