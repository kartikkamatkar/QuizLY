package com.auth_service.auth_service.service;

import com.auth_service.auth_service.entity.Badge;
import com.auth_service.auth_service.entity.UserGamification;
import com.auth_service.auth_service.repository.BadgeRepository;
import com.auth_service.auth_service.repository.UserBadgeRepository;
import com.auth_service.auth_service.repository.UserGamificationRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class GamificationServiceTest {

    @Mock
    private UserGamificationRepository gamificationRepository;

    @Mock
    private BadgeRepository badgeRepository;

    @Mock
    private UserBadgeRepository userBadgeRepository;

    @InjectMocks
    private GamificationService gamificationService;

    @Test
    void awardsXpAndLevelsUpCorrectly() {
        UserGamification existing = new UserGamification();
        existing.setUserId(1L);
        existing.setCurrentXp(80L);
        existing.setCurrentLevel(1);
        existing.setCurrentStreak(1);
        existing.setLastAttemptDate(LocalDate.now(ZoneOffset.UTC).minusDays(1));

        when(gamificationRepository.findByUserId(1L)).thenReturn(Optional.of(existing));
        when(gamificationRepository.save(any(UserGamification.class))).thenAnswer(inv -> inv.getArgument(0));
        when(badgeRepository.findByName("First Step")).thenReturn(Optional.of(new Badge("First Step", "desc", "img")));
        when(userBadgeRepository.existsByUserIdAndBadgeId(eq(1L), any())).thenReturn(false);

        UserGamification updated = gamificationService.processAttemptCompleted(1L, 5, 10);

        // 80 existing + (5 * 10) = 130 -> level 1 needs 100 -> level 2 with 30 XP
        assertEquals(2, updated.getCurrentLevel());
        assertEquals(30L, updated.getCurrentXp());
        assertEquals(2, updated.getCurrentStreak());
    }

    @Test
    void ignoresNegativeScoresForXp() {
        UserGamification existing = new UserGamification();
        existing.setUserId(2L);
        existing.setCurrentXp(40L);
        existing.setCurrentLevel(1);
        existing.setCurrentStreak(1);
        existing.setLastAttemptDate(LocalDate.now(ZoneOffset.UTC));

        when(gamificationRepository.findByUserId(2L)).thenReturn(Optional.of(existing));
        when(gamificationRepository.save(any(UserGamification.class))).thenAnswer(inv -> inv.getArgument(0));
        when(badgeRepository.findByName("First Step")).thenReturn(Optional.empty());

        UserGamification updated = gamificationService.processAttemptCompleted(2L, -5, 10);

        assertEquals(40L, updated.getCurrentXp());
        assertEquals(1, updated.getCurrentLevel());
    }
}
