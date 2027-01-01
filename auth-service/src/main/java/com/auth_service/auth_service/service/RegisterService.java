package com.auth_service.auth_service.service;

import com.auth_service.auth_service.entity.User;
import com.auth_service.auth_service.enums.Role;
import com.auth_service.auth_service.repository.RegisterRepo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class RegisterService {

    private static final Logger log = LoggerFactory.getLogger(RegisterService.class);

    private final BCryptPasswordEncoder encoder;
    private final RegisterRepo repo;
    private final EmailService emailService;
    private final OtpService otpService;
    private final RedisService redisService;

    public RegisterService(BCryptPasswordEncoder encoder,
                           RegisterRepo repo,
                           EmailService emailService,
                           OtpService otpService,
                           RedisService redisService) {
        this.encoder = encoder;
        this.repo = repo;
        this.emailService = emailService;
        this.otpService = otpService;
        this.redisService = redisService;
    }

    public String registerUser(User user) {
        String email = user.getEmail().trim().toLowerCase();
        if (repo.existsByEmail(email)) {
            throw new IllegalStateException("Email already exists");
        }

        String otp = otpService.otpService();
        redisService.saveOtp(email, otp);
        emailService.sendOtp(email, otp);

        user.setEmail(email);
        user.setPassword(encoder.encode(user.getPassword()));
        // Never allow self-escalation to ADMIN via email pattern on public registration
        user.setRole(Role.USER);

        redisService.saveUser(email, user);
        log.info("Pending registration saved and OTP sent for email={}", email);
        return "Registration successful. OTP sent to your email.";
    }
}
