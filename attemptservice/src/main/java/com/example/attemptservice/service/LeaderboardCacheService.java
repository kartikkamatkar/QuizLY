package com.example.attemptservice.service;

import com.example.attemptservice.dto.LeaderboardResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

@Service
public class LeaderboardCacheService {

    private static final Logger log = LoggerFactory.getLogger(LeaderboardCacheService.class);
    private static final String LEADERBOARD_KEY = "quizly:leaderboard";

    private final RedisTemplate<String, Object> redisTemplate;

    public LeaderboardCacheService(RedisTemplate<String, Object> redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    public void setScore(Long userId, Long totalScore) {
        if (userId == null || totalScore == null) {
            return;
        }
        redisTemplate.opsForZSet().add(LEADERBOARD_KEY, userId.toString(), totalScore.doubleValue());
    }

    public void incrementScore(Long userId, Long delta) {
        if (userId == null || delta == null) {
            return;
        }
        redisTemplate.opsForZSet().incrementScore(LEADERBOARD_KEY, userId.toString(), delta.doubleValue());
    }

    public List<LeaderboardResponse> getTopLeaderboard(int limit) {
        int safeLimit = Math.max(1, limit);
        Set<ZSetOperations.TypedTuple<Object>> range = redisTemplate.opsForZSet()
                .reverseRangeWithScores(LEADERBOARD_KEY, 0, safeLimit - 1);

        List<LeaderboardResponse> leaderboard = new ArrayList<>();
        if (range != null) {
            for (ZSetOperations.TypedTuple<Object> tuple : range) {
                if (tuple.getValue() == null || tuple.getScore() == null) {
                    continue;
                }
                try {
                    LeaderboardResponse res = new LeaderboardResponse();
                    res.setUserId(Long.parseLong(tuple.getValue().toString()));
                    res.setTotalScore(tuple.getScore().longValue());
                    leaderboard.add(res);
                } catch (NumberFormatException e) {
                    log.warn("Skipping non-numeric leaderboard key: {}", tuple.getValue());
                }
            }
        }
        return leaderboard;
    }

    public boolean hasLeaderboard() {
        Long size = redisTemplate.opsForZSet().size(LEADERBOARD_KEY);
        return size != null && size > 0;
    }

    public void clearLeaderboard() {
        redisTemplate.delete(LEADERBOARD_KEY);
    }
}
