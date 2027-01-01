package com.quizly.quizservice.service;

import com.quizly.quizservice.client.AttemptClient;
import com.quizly.quizservice.dto.*;
import com.quizly.quizservice.entity.Question;
import com.quizly.quizservice.entity.Quiz;
import com.quizly.quizservice.enums.Category;
import com.quizly.quizservice.enums.Difficulty;
import com.quizly.quizservice.mapper.QuizMapper;
import com.quizly.quizservice.repository.QuestionRepository;
import com.quizly.quizservice.repository.QuizRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

@Service
public class QuizService {

    private static final Logger log = LoggerFactory.getLogger(QuizService.class);

    private final QuizMapper quizMapper;
    private final QuestionRepository questionRepository;
    private final QuizRepository quizRepository;
    private final AttemptClient attemptClient;

    public QuizService(QuizRepository quizRepository,
                       QuizMapper quizMapper,
                       QuestionRepository questionRepository,
                       AttemptClient attemptClient) {
        this.quizRepository = quizRepository;
        this.quizMapper = quizMapper;
        this.questionRepository = questionRepository;
        this.attemptClient = attemptClient;
    }

    // Quiz methods
    public QuizResponse createQuiz(QuizRequest request) {
        Quiz quiz = quizMapper.toEntity(request);
        Quiz savedQuiz = quizRepository.save(quiz);
        return quizMapper.toResponse(savedQuiz);
    }

    public List<QuizResponse> getAllQuizzes() {
        return quizRepository.findAll().stream().map(quizMapper::toResponse).toList();
    }

    public QuizResponse getQuizById(Long id) {
        Quiz quiz = quizRepository.findById(id)
                .orElseThrow(() -> new NoSuchElementException("Quiz not found"));
        return quizMapper.toResponse(quiz);
    }

    public void deleteQuiz(Long id) {
        Quiz quiz = quizRepository.findById(id)
                .orElseThrow(() -> new NoSuchElementException("Quiz not found"));
        quizRepository.delete(quiz);
    }

    public StartQuizResponse startQuiz(Long quizId) {
        Quiz quiz = quizRepository.findById(quizId)
                .orElseThrow(() -> new NoSuchElementException("Quiz not found"));

        List<QuestionResponse> questions = questionRepository.findByQuizId(quizId)
                .stream()
                .map(quizMapper::toResponse)
                .toList();

        StartQuizResponse response = new StartQuizResponse();
        response.setQuizId(quiz.getId());
        response.setTitle(quiz.getTitle());
        response.setQuestions(questions);
        return response;
    }

    // Question methods
    public QuestionResponse addQuestion(QuestionRequest request) {
        Question question = quizMapper.toEntity(request);
        Question savedQuestion = questionRepository.save(question);
        return quizMapper.toResponse(savedQuestion);
    }

    public Page<QuestionResponse> getAllQuestions(int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = Math.max(1, Math.min(size, 100));
        return questionRepository.findAll(PageRequest.of(safePage, safeSize))
                .map(quizMapper::toResponse);
    }

    public QuestionResponse getQuestionById(Long id) {
        Question question = questionRepository.findById(id)
                .orElseThrow(() -> new NoSuchElementException("Question not found"));
        return quizMapper.toResponse(question);
    }

    public List<QuestionResponse> getQuestionsByCategory(Category category) {
        return questionRepository.findByCategory(category).stream().map(quizMapper::toResponse).toList();
    }

    public List<QuestionResponse> getQuestionsByDifficulty(Difficulty difficulty) {
        return questionRepository.findByDifficulty(difficulty).stream().map(quizMapper::toResponse).toList();
    }

    public List<QuestionResponse> getQuestionsByQuizId(Long quizId) {
        return questionRepository.findByQuizId(quizId).stream().map(quizMapper::toResponse).toList();
    }

    public QuestionResponse updateQuestion(Long id, QuestionRequest request) {
        Question question = questionRepository.findById(id)
                .orElseThrow(() -> new NoSuchElementException("Question not found"));
        question.setQuestion(request.getQuestion());
        question.setOptionA(request.getOptionA());
        question.setOptionB(request.getOptionB());
        question.setOptionC(request.getOptionC());
        question.setOptionD(request.getOptionD());
        question.setCorrectAnswer(request.getCorrectAnswer());
        question.setTopic(request.getTopic());
        question.setCategory(request.getCategory());
        question.setDifficulty(request.getDifficulty());
        return quizMapper.toResponse(questionRepository.save(question));
    }

    public void deleteQuestion(Long id) {
        Question question = questionRepository.findById(id)
                .orElseThrow(() -> new NoSuchElementException("Question not found"));
        questionRepository.delete(question);
    }

    public void addQuestionToQuiz(Long quizId, Long questionId) {
        Quiz quiz = quizRepository.findById(quizId)
                .orElseThrow(() -> new NoSuchElementException("Quiz not found"));
        Question question = questionRepository.findById(questionId)
                .orElseThrow(() -> new NoSuchElementException("Question not found"));

        question.setQuiz(quiz);
        questionRepository.save(question);
    }

    public List<QuestionResponse> getQuizQuestions(Long quizId) {
        return getQuestionsByQuizId(quizId);
    }

    public SubmitQuizResponse submitQuiz(SubmitQuizRequest request, String xUserId) {
        if (request == null || request.getQuizId() == null) {
            throw new IllegalArgumentException("quizId is required");
        }
        if (request.getUserId() == null) {
            throw new IllegalArgumentException("userId is required");
        }
        if (!quizRepository.existsById(request.getQuizId())) {
            throw new NoSuchElementException("Quiz not found");
        }

        List<Question> questions = questionRepository.findByQuizId(request.getQuizId());
        if (questions.isEmpty()) {
            throw new IllegalStateException("No questions found for this quiz");
        }

        Map<Long, String> answers = request.getAnswers() != null ? request.getAnswers() : Collections.emptyMap();
        int score = 0;
        for (Question question : questions) {
            String userAnswer = answers.get(question.getId());
            String correctAnswer = question.getCorrectAnswer();
            if (userAnswer != null && correctAnswer != null
                    && userAnswer.trim().equalsIgnoreCase(correctAnswer.trim())) {
                score++;
            }
        }

        AttemptRequest attempt = new AttemptRequest();
        attempt.setUserId(request.getUserId());
        attempt.setQuizId(request.getQuizId());
        attempt.setScore(score);
        attempt.setTotalQuestions(questions.size());

        try {
            Object saved = attemptClient.saveAttempt(attempt, xUserId);
            log.info("Attempt recorded via attempt-service for userId={}, quizId={}: {}",
                    request.getUserId(), request.getQuizId(), saved);
        } catch (Exception e) {
            log.error("Failed to record attempt for userId={}, quizId={}: {}",
                    request.getUserId(), request.getQuizId(), e.getMessage());
        }

        SubmitQuizResponse response = new SubmitQuizResponse();
        response.setScore(score);
        response.setTotalQuestions(questions.size());

        double percentage = ((double) score / questions.size()) * 100.0;
        response.setPercentage(percentage);

        if (percentage >= 80) {
            response.setFeedback("Excellent! Great job!");
        } else if (percentage >= 60) {
            response.setFeedback("Good work! Keep practicing!");
        } else if (percentage >= 40) {
            response.setFeedback("Fair attempt. Review the material and try again.");
        } else {
            response.setFeedback("Need more practice. Don't give up!");
        }

        return response;
    }
}
