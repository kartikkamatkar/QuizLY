package com.auth_service.auth_service.controller;

import com.auth_service.auth_service.dto.OTPVerifyRequest;
import com.auth_service.auth_service.dto.ResetPasswordRequest;
import com.auth_service.auth_service.entity.User;
import com.auth_service.auth_service.jwt.JwtUtil;
import com.auth_service.auth_service.repository.RegisterRepo;
import com.auth_service.auth_service.service.EmailService;
import com.auth_service.auth_service.service.OtpService;
import com.auth_service.auth_service.service.RedisService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

@RestController
@RequestMapping("/auth")
public class AuthController {

    private static final Logger log = LoggerFactory.getLogger(AuthController.class);

    private final BCryptPasswordEncoder encoder;
    private final RedisService redisService;
    private final RegisterRepo repo;
    private final JwtUtil jwtUtil;
    private final OtpService otpService;
    private final EmailService emailService;

    public AuthController(BCryptPasswordEncoder encoder,
                          RedisService redisService,
                          RegisterRepo repo,
                          JwtUtil jwtUtil,
                          OtpService otpService,
                          EmailService emailService) {
        this.encoder = encoder;
        this.redisService = redisService;
        this.repo = repo;
        this.jwtUtil = jwtUtil;
        this.otpService = otpService;
        this.emailService = emailService;
    }

    @GetMapping("/stats")
    public String stats() {
        return "Admin Access Granted";
    }

    @PostMapping("/logout")
    public ResponseEntity<String> logout(HttpServletRequest request) {
        String token = extractBearerToken(request);
        if (token == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body("Token Missing");
        }
        redisService.blacklistToken(token);
        return ResponseEntity.ok("Logged out successfully");
    }

    @PostMapping("/verifyotp")
    public ResponseEntity<String> verifyotp(@Valid @RequestBody OTPVerifyRequest request) {
        String email = request.getEmail().trim().toLowerCase();
        String savedOtp = redisService.getOTP(email);

        if (savedOtp == null) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body("OTP Expired");
        }
        if (!savedOtp.equals(request.getOtp().trim())) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body("Invalid OTP");
        }

        Object cachedUser = redisService.getUser(email);
        if (!(cachedUser instanceof User user)) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body("User Data Expired");
        }

        User savedUser = repo.save(user);
        redisService.deleteUser(email);
        redisService.deleteOtp(email);

        String role = savedUser.getRole() != null ? savedUser.getRole().name() : "USER";
        return ResponseEntity.ok(jwtUtil.generateToken(savedUser.getEmail(), role, savedUser.getId()));
    }

    @PostMapping("/forgetpass")
    public ResponseEntity<String> forgetpass(@RequestBody Map<String, String> body) {
        String rawEmail = body != null ? body.get("email") : null;
        if (rawEmail == null || rawEmail.isBlank()) {
            return ResponseEntity.badRequest().body("Email is required");
        }

        String email = rawEmail.trim().toLowerCase();
        Optional<User> dbUser = repo.findByEmail(email);
        if (dbUser.isPresent()) {
            String otp = otpService.otpService();
            redisService.saveOtp(email, otp);
            emailService.sendOtp(email, otp);
            log.info("Password reset OTP sent for email={}", email);
        }
        // Generic response prevents account enumeration
        return ResponseEntity.ok("If the email exists, a reset OTP has been sent.");
    }

    @PostMapping("/resetpass")
    public ResponseEntity<String> resetpass(@Valid @RequestBody ResetPasswordRequest request) {
        String email = request.getEmail().trim().toLowerCase();
        String savedOtp = redisService.getOTP(email);
        if (savedOtp == null) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body("OTP Expired");
        }
        if (!savedOtp.equals(request.getOtp().trim())) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body("Invalid OTP");
        }

        Optional<User> userOpt = repo.findByEmail(email);
        if (userOpt.isEmpty()) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body("User Not Found");
        }

        User user = userOpt.get();
        user.setPassword(encoder.encode(request.getNewPassword()));
        repo.save(user);
        redisService.deleteOtp(email);
        return ResponseEntity.ok("Password Reset Successfully");
    }

    @GetMapping("/me")
    public ResponseEntity<?> me(HttpServletRequest request) {
        String token = extractBearerToken(request);
        if (token == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body("Token Missing");
        }

        try {
            String email = jwtUtil.extractUsername(token);
            Optional<User> userOpt = repo.findByEmail(email);
            if (userOpt.isEmpty()) {
                return ResponseEntity.status(HttpStatus.NOT_FOUND).body("User Not Found");
            }

            User user = userOpt.get();
            Map<String, Object> profile = new LinkedHashMap<>();
            profile.put("id", user.getId());
            profile.put("name", user.getName());
            profile.put("email", user.getEmail());
            profile.put("role", user.getRole());
            return ResponseEntity.ok(profile);
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body("Invalid or Expired Token");
        }
    }

    @GetMapping("/validate")
    public ResponseEntity<?> validateToken(HttpServletRequest request) {
        String token = extractBearerToken(request);
        if (token == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body("Token Missing");
        }

        try {
            String email = jwtUtil.extractUsername(token);
            Optional<User> userOpt = repo.findByEmail(email);
            if (userOpt.isEmpty()) {
                return ResponseEntity.status(HttpStatus.NOT_FOUND).body("User Not Found");
            }

            User user = userOpt.get();
            return ResponseEntity.ok(Map.of(
                    "valid", true,
                    "email", user.getEmail(),
                    "role", user.getRole()
            ));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("valid", false));
        }
    }

    private String extractBearerToken(HttpServletRequest request) {
        String authHeader = request.getHeader("Authorization");
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            return null;
        }
        String token = authHeader.substring(7).trim();
        return token.isEmpty() ? null : token;
    }
}
