package com.auth_service.auth_service.controller;

import com.auth_service.auth_service.entity.RefreshToken;
import com.auth_service.auth_service.entity.User;
import com.auth_service.auth_service.service.LoginService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/auth")
public class LoginController {

    private final LoginService service;

    public LoginController(LoginService service) {
        this.service = service;
    }

    @PostMapping("/login")
    public ResponseEntity<String> login(@RequestBody User user) {
        String result = service.loginuser(user);
        if ("Invalid Credentials".equals(result)
                || "Email required".equals(result)
                || "Password required".equals(result)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(result);
        }
        return ResponseEntity.ok(result);
    }

    @PostMapping("/refresh")
    public ResponseEntity<String> refresh(@RequestBody RefreshToken request) {
        return ResponseEntity
                .status(HttpStatus.NOT_IMPLEMENTED)
                .body("Refresh Token Pending");
    }
}
