package com.auth_service.auth_service.service;

import com.auth_service.auth_service.entity.User;
import com.auth_service.auth_service.jwt.JwtUtil;
import com.auth_service.auth_service.repository.RegisterRepo;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.Optional;

@Service
public class LoginService {

    private final BCryptPasswordEncoder encoder;
    private final JwtUtil jwtUtil;
    private final RegisterRepo repo;

    public LoginService(BCryptPasswordEncoder encoder,
                        JwtUtil jwtUtil,
                        RegisterRepo repo) {
        this.encoder = encoder;
        this.jwtUtil = jwtUtil;
        this.repo = repo;
    }

    public String loginuser(User user) {
        if (user == null || user.getEmail() == null || user.getEmail().isBlank()) {
            return "Email required";
        }
        if (user.getPassword() == null || user.getPassword().isBlank()) {
            return "Password required";
        }

        Optional<User> dbUserOpt = repo.findByEmail(user.getEmail().trim().toLowerCase());
        if (dbUserOpt.isEmpty()) {
            return "Invalid Credentials";
        }

        User dbUser = dbUserOpt.get();
        if (encoder.matches(user.getPassword(), dbUser.getPassword())) {
            String role = dbUser.getRole() != null ? dbUser.getRole().name() : "USER";
            return jwtUtil.generateToken(dbUser.getEmail(), role, dbUser.getId());
        }

        return "Invalid Credentials";
    }
}
