package com.auth_service.auth_service.service;

import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import java.util.concurrent.TimeUnit;

@Service
public class RedisService {

    private static final String BLACKLIST_PREFIX = "BLACKLIST:";
    private static final String OTP_PREFIX = "OTP:";
    private static final String USER_PREFIX = "USER:";

    private final RedisTemplate<String, Object> redisTemplate;

    public RedisService(RedisTemplate<String, Object> redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    public void blacklistToken(String token) {
        if (token != null && !token.isBlank()) {
            redisTemplate.opsForValue().set(BLACKLIST_PREFIX + token, "BLACKLISTED", 1, TimeUnit.HOURS);
        }
    }

    public boolean isBlacklisted(String token) {
        if (token == null || token.isBlank()) {
            return false;
        }
        return Boolean.TRUE.equals(redisTemplate.hasKey(BLACKLIST_PREFIX + token));
    }

    public void saveOtp(String email, String otp) {
        redisTemplate.opsForValue().set(OTP_PREFIX + email.toLowerCase(), otp, 5, TimeUnit.MINUTES);
    }

    public String getOTP(String email) {
        if (email == null || email.isBlank()) {
            return null;
        }
        Object value = redisTemplate.opsForValue().get(OTP_PREFIX + email.toLowerCase());
        return value != null ? value.toString() : null;
    }

    public void deleteOtp(String email) {
        if (email != null && !email.isBlank()) {
            redisTemplate.delete(OTP_PREFIX + email.toLowerCase());
        }
    }

    public void saveUser(String email, Object user) {
        redisTemplate.opsForValue().set(USER_PREFIX + email.toLowerCase(), user, 5, TimeUnit.MINUTES);
    }

    public Object getUser(String email) {
        if (email == null || email.isBlank()) {
            return null;
        }
        return redisTemplate.opsForValue().get(USER_PREFIX + email.toLowerCase());
    }

    public void deleteUser(String email) {
        if (email != null && !email.isBlank()) {
            redisTemplate.delete(USER_PREFIX + email.toLowerCase());
        }
    }
}
