package com.quizly.competitionservice.controller;

import com.quizly.competitionservice.entity.Competition;
import com.quizly.competitionservice.entity.Participant;
import com.quizly.competitionservice.repository.CompetitionRepository;
import com.quizly.competitionservice.repository.ParticipantRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.messaging.handler.annotation.DestinationVariable;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Optional;

@Controller
public class LobbyWebSocketController {

    private static final Logger log = LoggerFactory.getLogger(LobbyWebSocketController.class);

    private final SimpMessagingTemplate messagingTemplate;
    private final CompetitionRepository competitionRepository;
    private final ParticipantRepository participantRepository;

    public LobbyWebSocketController(SimpMessagingTemplate messagingTemplate,
                                    CompetitionRepository competitionRepository,
                                    ParticipantRepository participantRepository) {
        this.messagingTemplate = messagingTemplate;
        this.competitionRepository = competitionRepository;
        this.participantRepository = participantRepository;
    }

    @MessageMapping("/room/{roomCode}/join")
    @Transactional
    public void joinRoom(@DestinationVariable String roomCode, @Payload Map<String, Object> payload) {
        if (payload == null) {
            return;
        }
        String code = roomCode.toUpperCase();
        Long userId = toLong(payload.get("userId"));
        String userName = payload.get("userName") instanceof String s ? s.trim() : null;
        if (userId == null || userName == null || userName.isEmpty()) {
            log.warn("Ignoring malformed join payload for room {}", code);
            return;
        }

        Optional<Competition> compOpt = competitionRepository.findByRoomCode(code);
        if (compOpt.isEmpty() || !"LOBBY".equals(compOpt.get().getStatus())) {
            log.warn("Ignoring join for non-existent or non-LOBBY room {}", code);
            return;
        }

        if (participantRepository.findByRoomCodeAndUserId(code, userId).isEmpty()) {
            Participant p = new Participant();
            p.setRoomCode(code);
            p.setUserId(userId);
            p.setUserName(userName);
            p.setScore(0);
            p.setSubmitted(false);
            participantRepository.save(p);
        }

        List<Participant> participants = participantRepository.findByRoomCode(code);
        messagingTemplate.convertAndSend("/topic/room/" + code, Map.of(
                "type", "USER_JOINED",
                "userName", userName,
                "participants", participants
        ));
    }

    @MessageMapping("/room/{roomCode}/start")
    @Transactional
    public void startRoom(@DestinationVariable String roomCode, @Payload Map<String, Object> payload) {
        if (payload == null) {
            return;
        }
        String code = roomCode.toUpperCase();
        Long hostUserId = toLong(payload.get("hostUserId"));
        if (hostUserId == null) {
            return;
        }

        Optional<Competition> compOpt = competitionRepository.findByRoomCode(code);
        if (compOpt.isPresent()) {
            Competition comp = compOpt.get();
            if (comp.getHostUserId().equals(hostUserId) && "LOBBY".equals(comp.getStatus())) {
                comp.setStatus("ACTIVE");
                competitionRepository.save(comp);

                messagingTemplate.convertAndSend("/topic/room/" + code, Map.of(
                        "type", "COMPETITION_STARTED",
                        "status", "ACTIVE"
                ));
            }
        }
    }

    @MessageMapping("/room/{roomCode}/score")
    @Transactional
    public void updateScore(@DestinationVariable String roomCode, @Payload Map<String, Object> payload) {
        if (payload == null) {
            return;
        }
        String code = roomCode.toUpperCase();
        Long userId = toLong(payload.get("userId"));
        Integer score = toInteger(payload.get("score"));
        if (userId == null || score == null || score < 0) {
            log.warn("Ignoring malformed score payload for room {}", code);
            return;
        }

        Optional<Competition> compOpt = competitionRepository.findByRoomCode(code);
        if (compOpt.isEmpty() || !"ACTIVE".equals(compOpt.get().getStatus())) {
            return;
        }

        Optional<Participant> partOpt = participantRepository.findByRoomCodeAndUserId(code, userId);
        if (partOpt.isEmpty()) {
            return;
        }

        Participant p = partOpt.get();
        if (Boolean.TRUE.equals(p.getSubmitted())) {
            return;
        }
        p.setScore(score);
        p.setSubmitted(true);
        participantRepository.save(p);

        List<Participant> participants = participantRepository.findByRoomCode(code);
        Competition comp = compOpt.get();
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

    private Long getLongValue(Object value) {
        if (value == null) return null;
        if (value instanceof Number) {
            return ((Number) value).longValue();
        } else if (value instanceof String) {
            try {
                return Long.valueOf((String) value);
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return null;
    }

    private Integer getIntegerValue(Object value) {
        if (value == null) return null;
        if (value instanceof Number) {
            return ((Number) value).intValue();
        } else if (value instanceof String) {
            try {
                return Integer.valueOf((String) value);
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return null;
    }
}
