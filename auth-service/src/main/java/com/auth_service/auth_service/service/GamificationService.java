package com.auth_service.auth_service.service;

import com.auth_service.auth_service.entity.Badge;
import com.auth_service.auth_service.entity.UserBadge;
import com.auth_service.auth_service.entity.UserGamification;
import com.auth_service.auth_service.repository.BadgeRepository;
import com.auth_service.auth_service.repository.UserBadgeRepository;
import com.auth_service.auth_service.repository.UserGamificationRepository;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

@Service
public class GamificationService {

    private static final Logger log = LoggerFactory.getLogger(GamificationService.class);

    private final UserGamificationRepository gamificationRepository;
    private final BadgeRepository badgeRepository;
    private final UserBadgeRepository userBadgeRepository;

    public GamificationService(UserGamificationRepository gamificationRepository,
                               BadgeRepository badgeRepository,
                               UserBadgeRepository userBadgeRepository) {
        this.gamificationRepository = gamificationRepository;
        this.badgeRepository = badgeRepository;
        this.userBadgeRepository = userBadgeRepository;
    }

    @PostConstruct
    public void initBadges() {
        ensureBadgeExists("First Step", "Completed your first quiz attempt!", "badge_first_step.png");
        ensureBadgeExists("Streak Starter", "Achieved a 3-day daily streak!", "badge_streak_3.png");
        ensureBadgeExists("Master Climber", "Reached Level 5 in progression!", "badge_level_5.png");
    }

    private void ensureBadgeExists(String name, String description, String imageUrl) {
        if (badgeRepository.findByName(name).isEmpty()) {
            try {
                badgeRepository.save(new Badge(name, description, imageUrl));
            } catch (Exception e) {
                log.debug("Badge '{}' already initialized by another instance: {}", name, e.getMessage());
            }
        }
    }

    @Transactional
    public UserGamification processAttemptCompleted(Long userId, int score, int totalQuestions) {
        if (userId == null) {
            throw new IllegalArgumentException("userId must not be null");
        }
        int safeScore = Math.max(0, score);

        UserGamification stats = gamificationRepository.findByUserId(userId)
                .orElseGet(() -> {
                    UserGamification newStats = new UserGamification();
                    newStats.setUserId(userId);
                    return gamificationRepository.save(newStats);
                });

        // 1. Award 10 XP per correct answer
        long xpGained = safeScore * 10L;
        long totalXp = stats.getCurrentXp() + xpGained;

        // 2. Level Up: XP needed for next level = currentLevel * 100
        int level = stats.getCurrentLevel();
        long xpNeeded = level * 100L;
        while (totalXp >= xpNeeded) {
            totalXp -= xpNeeded;
            level++;
            xpNeeded = level * 100L;
        }
        stats.setCurrentLevel(level);
        stats.setCurrentXp(totalXp);

        // 3. Streak Calculation (UTC for consistency across instances)
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        LocalDate lastDate = stats.getLastAttemptDate();

        if (lastDate == null) {
            stats.setCurrentStreak(1);
        } else if (lastDate.equals(today.minusDays(1))) {
            stats.setCurrentStreak(stats.getCurrentStreak() + 1);
        } else if (lastDate.isBefore(today.minusDays(1))) {
            stats.setCurrentStreak(1);
        }
        stats.setLastAttemptDate(today);

        UserGamification savedStats = gamificationRepository.save(stats);

        // 4. Process Badge unlocking conditions
        checkAndUnlockBadges(userId, savedStats);

        return savedStats;
    }

    private void checkAndUnlockBadges(Long userId, UserGamification stats) {
        unlockBadgeIfEligible(userId, "First Step");
        if (stats.getCurrentStreak() >= 3) {
            unlockBadgeIfEligible(userId, "Streak Starter");
        }
        if (stats.getCurrentLevel() >= 5) {
            unlockBadgeIfEligible(userId, "Master Climber");
        }
    }

    private void unlockBadgeIfEligible(Long userId, String badgeName) {
        Optional<Badge> badgeOpt = badgeRepository.findByName(badgeName);
        if (badgeOpt.isPresent()) {
            Badge badge = badgeOpt.get();
            if (!userBadgeRepository.existsByUserIdAndBadgeId(userId, badge.getId())) {
                UserBadge userBadge = new UserBadge();
                userBadge.setUserId(userId);
                userBadge.setBadge(badge);
                userBadge.setUnlockedAt(LocalDateTime.now(ZoneOffset.UTC));
                userBadgeRepository.save(userBadge);
                log.info("Unlocked badge '{}' for userId={}", badgeName, userId);
            }
        }
    }

    public List<UserBadge> getUserBadges(Long userId) {
        return userBadgeRepository.findByUserId(userId);
    }

    public Optional<UserGamification> getUserGamification(Long userId) {
        return gamificationRepository.findByUserId(userId);
    }
}
