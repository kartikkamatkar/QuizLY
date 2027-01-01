package com.quizly.competitionservice.controller;

import com.quizly.competitionservice.entity.Competition;
import com.quizly.competitionservice.repository.CompetitionRepository;
import com.quizly.competitionservice.repository.ParticipantRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.messaging.simp.SimpMessagingTemplate;

import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CompetitionControllerTest {

    @Mock
    private CompetitionRepository competitionRepository;

    @Mock
    private ParticipantRepository participantRepository;

    @Mock
    private SimpMessagingTemplate messagingTemplate;

    @InjectMocks
    private CompetitionController controller;

    @Test
    void returnsBadRequestWhenRequiredFieldsAreMissing() {
        ResponseEntity<?> response = controller.createCompetition(Map.of("title", "Only Title"));
        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        verifyNoInteractions(competitionRepository);
    }

    @Test
    void forbidsNonHostFromStartingCompetition() {
        Competition comp = new Competition();
        comp.setRoomCode("ABC123");
        comp.setHostUserId(1L);
        comp.setStatus("LOBBY");

        when(competitionRepository.findByRoomCode("ABC123")).thenReturn(Optional.of(comp));

        ResponseEntity<?> response = controller.startCompetition("abc123", 99L);
        assertEquals(HttpStatus.FORBIDDEN, response.getStatusCode());
        verify(competitionRepository, never()).save(any());
    }

    @Test
    void rejectsScoreSubmissionWhenCompetitionIsNotActive() {
        Competition comp = new Competition();
        comp.setRoomCode("XYZ999");
        comp.setStatus("LOBBY");

        when(competitionRepository.findByRoomCode("XYZ999")).thenReturn(Optional.of(comp));

        ResponseEntity<?> response = controller.submitScore("xyz999", Map.of("userId", 1, "score", 5));
        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
    }
}
