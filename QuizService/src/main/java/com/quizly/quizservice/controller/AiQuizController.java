package com.quizly.quizservice.controller;

import com.quizly.quizservice.dto.QuestionRequest;
import com.quizly.quizservice.dto.QuestionResponse;
import com.quizly.quizservice.entity.Question;
import com.quizly.quizservice.entity.Quiz;
import com.quizly.quizservice.enums.Category;
import com.quizly.quizservice.enums.Difficulty;
import com.quizly.quizservice.mapper.QuizMapper;
import com.quizly.quizservice.repository.QuestionRepository;
import com.quizly.quizservice.repository.QuizRepository;
import com.quizly.quizservice.service.AiService;
import com.quizly.quizservice.service.VectorSearchService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.Optional;

@RestController
@RequestMapping("/api/ai")
public class AiQuizController {

    private static final Logger log = LoggerFactory.getLogger(AiQuizController.class);

    private final AiService aiService;
    private final VectorSearchService vectorSearchService;
    private final QuizRepository quizRepository;
    private final QuestionRepository questionRepository;
    private final QuizMapper quizMapper;

    public AiQuizController(AiService aiService,
                            VectorSearchService vectorSearchService,
                            QuizRepository quizRepository,
                            QuestionRepository questionRepository,
                            QuizMapper quizMapper) {
        this.aiService = aiService;
        this.vectorSearchService = vectorSearchService;
        this.quizRepository = quizRepository;
        this.questionRepository = questionRepository;
        this.quizMapper = quizMapper;
    }

    @PostMapping("/quiz-generate")
    @Transactional
    public ResponseEntity<?> generateQuiz(@RequestBody Map<String, Object> body) {
        if (body == null) {
            return ResponseEntity.badRequest().body("Request body is required");
        }
        String topic = body.get("topic") instanceof String s ? s.trim() : null;
        String category = body.get("category") instanceof String s ? s.trim() : null;
        String difficulty = body.get("difficulty") instanceof String s ? s.trim() : null;
        String title = body.get("title") instanceof String s ? s.trim() : null;

        if (isBlank(topic) || isBlank(category) || isBlank(difficulty) || isBlank(title)) {
            return ResponseEntity.badRequest().body("Missing required parameters (topic, category, difficulty, title)");
        }

        Category parsedCategory;
        Difficulty parsedDifficulty;
        try {
            parsedCategory = Category.valueOf(category.toUpperCase());
            parsedDifficulty = Difficulty.valueOf(difficulty.toUpperCase());
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body("Invalid category or difficulty value");
        }

        int count = 5;
        Object rawCount = body.get("questionCount");
        if (rawCount instanceof Number n) {
            count = n.intValue();
        } else if (rawCount instanceof String s) {
            try {
                count = Integer.parseInt(s.trim());
            } catch (NumberFormatException e) {
                return ResponseEntity.badRequest().body("questionCount must be a valid integer");
            }
        }
        count = Math.max(1, Math.min(count, 25));

        try {
            // Generate questions BEFORE persisting Quiz to avoid orphaned empty quizzes on failure
            List<QuestionRequest> questionsReq = aiService.generateQuestions(
                    topic, parsedCategory.name(), parsedDifficulty.name(), count);

            Quiz quiz = new Quiz();
            quiz.setTitle(title);
            quiz.setCategory(parsedCategory);
            quiz.setDifficulty(parsedDifficulty);
            Quiz savedQuiz = quizRepository.save(quiz);

            List<Question> entities = questionsReq.stream().map(req -> {
                Question q = new Question();
                q.setQuestion(req.getQuestion());
                q.setOptionA(req.getOptionA());
                q.setOptionB(req.getOptionB());
                q.setOptionC(req.getOptionC());
                q.setOptionD(req.getOptionD());
                q.setCorrectAnswer(req.getCorrectAnswer());
                q.setTopic(req.getTopic());
                q.setCategory(req.getCategory());
                q.setDifficulty(req.getDifficulty());
                q.setQuiz(savedQuiz);
                return q;
            }).toList();

            List<Question> savedQuestions = questionRepository.saveAll(entities);
            for (Question savedQ : savedQuestions) {
                try {
                    vectorSearchService.addQuestion(savedQ);
                } catch (Exception ve) {
                    log.warn("Could not index questionId={} in Vector DB: {}", savedQ.getId(), ve.getMessage());
                }
            }

            List<QuestionResponse> responses = savedQuestions.stream()
                    .map(quizMapper::toResponse)
                    .toList();

            return ResponseEntity.ok(Map.of(
                    "quizId", savedQuiz.getId(),
                    "title", savedQuiz.getTitle(),
                    "questions", responses
            ));
        } catch (Exception e) {
            log.error("AI Quiz Generation failed", e);
            return ResponseEntity.status(500).body("AI Quiz Generation failed");
        }
    }

    @GetMapping("/explain/{questionId}")
    public ResponseEntity<?> explainAnswer(@PathVariable Long questionId) {
        Optional<Question> qOpt = questionRepository.findById(questionId);
        if (qOpt.isEmpty()) {
            return ResponseEntity.status(404).body("Question not found");
        }

        Question q = qOpt.get();
        String options = "A: " + q.getOptionA() + ", B: " + q.getOptionB()
                + ", C: " + q.getOptionC() + ", D: " + q.getOptionD();

        try {
            String explanation = aiService.explainAnswer(q.getQuestion(), q.getCorrectAnswer(), options);
            return ResponseEntity.ok(Map.of(
                    "questionId", questionId,
                    "question", q.getQuestion(),
                    "correctAnswer", q.getCorrectAnswer(),
                    "explanation", explanation
            ));
        } catch (Exception e) {
            log.error("Failed to generate AI explanation for questionId={}", questionId, e);
            return ResponseEntity.status(500).body("Failed to generate AI explanation");
        }
    }

    @GetMapping("/questions/search")
    public ResponseEntity<?> semanticSearch(@RequestParam String query,
                                            @RequestParam(defaultValue = "5") int limit) {
        int safeLimit = Math.max(1, Math.min(limit, 50));
        try {
            List<Document> matchedDocs = vectorSearchService.searchQuestions(query, safeLimit);
            return ResponseEntity.ok(matchedDocs);
        } catch (Exception e) {
            log.error("Semantic search failed", e);
            return ResponseEntity.status(500).body("Semantic search failed");
        }
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
