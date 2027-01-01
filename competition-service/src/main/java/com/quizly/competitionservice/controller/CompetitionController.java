package com.quizly.competitionservice.controller;

import com.quizly.competitionservice.dto.CreateCompetitionRequest;
import com.quizly.competitionservice.dto.JoinCompetitionRequest;
import com.quizly.competitionservice.dto.SubmitScoreRequest;
import com.quizly.competitionservice.entity.Competition;
import com.quizly.competitionservice.entity.Participant;
import com.quizly.competitionservice.repository.CompetitionRepository;
import com.quizly.competitionservice.repository.ParticipantRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.security.SecureRandom;
import java.util.*;

@RestController
@RequestMapping("/api/competitions")
public class CompetitionController {

    private static final Logger log = LoggerFactory.getLogger(CompetitionController.class);
    private static final String ROOM_CHARS = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final CompetitionRepository competitionRepository;
    private final ParticipantRepository participantRepository;
    private final SimpMessagingTemplate messagingTemplate;

    public CompetitionController(CompetitionRepository competitionRepository,
                                 ParticipantRepository participantRepository,
                                 SimpMessagingTemplate messagingTemplate) {
        this.competitionRepository = competitionRepository;
        this.participantRepository = participantRepository;
        this.messagingTemplate = messagingTemplate;
    }

    private String generateRoomCode() {
        StringBuilder sb = new StringBuilder(6);
        for (int i = 0; i < 6; i++) {
            sb.append(ROOM_CHARS.charAt(RANDOM.nextInt(ROOM_CHARS.length())));
        }
        return sb.toString();
    }

    @PostMapping
    @Transactional
    public ResponseEntity<?> createCompetition(@RequestBody Map<String, Object> request) {
        if (request == null) {
            return ResponseEntity.badRequest().body("Request body is required");
        }
        String title = asString(request.get("title"));
        String category = asString(request.get("category"));
        Integer questionCount = toInteger(request.get("questionCount"));
        Integer timeLimit = toInteger(request.get("timeLimit"));
        Long hostUserId = toLong(request.get("hostUserId"));
        String hostUserName = asString(request.get("hostUserName"));

        if (isBlank(title) || isBlank(category) || hostUserId == null) {
            return ResponseEntity.badRequest().body("Missing required lobby details (title, category, hostUserId)");
        }

        try {
            String code;
            do {
                code = generateRoomCode();
            } while (competitionRepository.findByRoomCode(code).isPresent());

            Competition comp = new Competition();
            comp.setRoomCode(code);
            comp.setTitle(title.trim());
            comp.setCategory(category.trim());
            comp.setQuestionCount(questionCount != null ? Math.max(1, Math.min(questionCount, 50)) : 10);
            comp.setTimeLimit(timeLimit != null ? Math.max(1, Math.min(timeLimit, 120)) : 15);
            comp.setHostUserId(hostUserId);
            comp.setStatus("LOBBY");

            Competition savedComp = competitionRepository.save(comp);

            Participant host = new Participant();
            host.setRoomCode(code);
            host.setUserId(hostUserId);
            host.setUserName(!isBlank(hostUserName) ? hostUserName.trim() : "Host");
            host.setScore(0);
            host.setSubmitted(false);
            participantRepository.save(host);

            return ResponseEntity.status(HttpStatus.CREATED).body(savedComp);
        } catch (Exception e) {
            log.error("Error creating competition", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body("Error creating competition");
        }
    }

    @GetMapping("/{roomCode}")
    public ResponseEntity<?> getCompetitionDetails(@PathVariable String roomCode) {
        String code = roomCode.toUpperCase();
        Optional<Competition> compOpt = competitionRepository.findByRoomCode(code);
        if (compOpt.isEmpty()) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body("Competition room not found");
        }

        Map<String, Object> response = new HashMap<>();
        response.put("competition", compOpt.get());
        response.put("participants", participantRepository.findByRoomCode(code));
        return ResponseEntity.ok(response);
    }

    @PostMapping("/{roomCode}/join")
    @Transactional
    public ResponseEntity<?> joinCompetition(@PathVariable String roomCode,
                                             @RequestBody Map<String, Object> request) {
        String code = roomCode.toUpperCase();
        Optional<Competition> compOpt = competitionRepository.findByRoomCode(code);
        if (compOpt.isEmpty()) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body("Competition room not found");
        }

        Competition comp = compOpt.get();
        if (!"LOBBY".equals(comp.getStatus())) {
            return ResponseEntity.badRequest().body("Competition has already started or completed");
        }

        Long userId = request != null ? toLong(request.get("userId")) : null;
        String userName = request != null ? asString(request.get("userName")) : null;
        if (userId == null || isBlank(userName)) {
            return ResponseEntity.badRequest().body("User ID and Name are required");
        }

        try {
            if (participantRepository.findByRoomCodeAndUserId(code, userId).isEmpty()) {
                Participant p = new Participant();
                p.setRoomCode(code);
                p.setUserId(userId);
                p.setUserName(userName.trim());
                p.setScore(0);
                p.setSubmitted(false);
                participantRepository.save(p);
            }

            List<Participant> participants = participantRepository.findByRoomCode(code);
            messagingTemplate.convertAndSend("/topic/room/" + code, Map.of(
                    "type", "USER_JOINED",
                    "userName", userName.trim(),
                    "participants", participants
            ));
            return ResponseEntity.ok(participants);
        } catch (Exception e) {
            log.error("Error joining room {}", code, e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body("Error joining room");
        }
    }

    @PostMapping("/{roomCode}/start")
    @Transactional
    public ResponseEntity<?> startCompetition(@PathVariable String roomCode,
                                              @RequestParam Long userId) {
        String code = roomCode.toUpperCase();
        Optional<Competition> compOpt = competitionRepository.findByRoomCode(code);
        if (compOpt.isEmpty()) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body("Competition room not found");
        }

        Competition comp = compOpt.get();
        if (!comp.getHostUserId().equals(userId)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Only the host can start the competition");
        }
        if (!"LOBBY".equals(comp.getStatus())) {
            return ResponseEntity.badRequest().body("Competition cannot be started in state: " + comp.getStatus());
        }

        comp.setStatus("ACTIVE");
        Competition updatedComp = competitionRepository.save(comp);

        messagingTemplate.convertAndSend("/topic/room/" + code, Map.of(
                "type", "COMPETITION_STARTED",
                "status", "ACTIVE"
        ));
        return ResponseEntity.ok(updatedComp);
    }

    @PostMapping("/{roomCode}/submit")
    @Transactional
    public ResponseEntity<?> submitScore(@PathVariable String roomCode,
                                         @RequestBody Map<String, Object> request) {
        String code = roomCode.toUpperCase();
        Optional<Competition> compOpt = competitionRepository.findByRoomCode(code);
        if (compOpt.isEmpty()) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body("Competition room not found");
        }

        Competition comp = compOpt.get();
        if (!"ACTIVE".equals(comp.getStatus())) {
            return ResponseEntity.badRequest().body("Scores can only be submitted while competition is ACTIVE");
        }

        Long userId = request != null ? toLong(request.get("userId")) : null;
        Integer score = request != null ? toInteger(request.get("score")) : null;
        if (userId == null || score == null || score < 0) {
            return ResponseEntity.badRequest().body("Valid User ID and non-negative Score are required");
        }

        try {
            Optional<Participant> partOpt = participantRepository.findByRoomCodeAndUserId(code, userId);
            if (partOpt.isEmpty()) {
                return ResponseEntity.status(HttpStatus.NOT_FOUND).body("Participant not registered in this room");
            }

            Participant p = partOpt.get();
            if (Boolean.TRUE.equals(p.getSubmitted())) {
                return ResponseEntity.status(HttpStatus.CONFLICT).body("Score already submitted");
            }

            p.setScore(score);
            p.setSubmitted(true);
            participantRepository.save(p);

            List<Participant> participants = participantRepository.findByRoomCode(code);
            boolean allSubmitted = !participants.isEmpty()
                    && participants.stream().allMatch(part -> Boolean.TRUE.equals(part.getSubmitted()));
            if (allSubmitted) {
                comp.setStatus("COMPLETED");
                competitionRepository.save(comp);
            }

            messagingTemplate.convertAndSend("/topic/room/" + code, Map.of(
                    "type", "LEADERBOARD_UPDATE",
                    "status", comp.getStatus(),
                    "participants", participants
            ));
            return ResponseEntity.ok(participants);
        } catch (Exception e) {
            log.error("Error submitting score in room {}", code, e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body("Error submitting score");
        }
    }

    private Long toLong(Object value) {
        if (value instanceof Number n) return n.longValue();
        if (value instanceof String s) {
            try { return Long.parseLong(s.trim()); } catch (NumberFormatException ignored) { return null; }
        }
        return null;
    }

    private Integer toInteger(Object value) {
        if (value instanceof Number n) return n.intValue();
        if (value instanceof String s) {
            try { return Integer.parseInt(s.trim()); } catch (NumberFormatException ignored) { return null; }
        }
        return null;
    }

    private String asString(Object value) {
        return value instanceof String s ? s : null;
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
