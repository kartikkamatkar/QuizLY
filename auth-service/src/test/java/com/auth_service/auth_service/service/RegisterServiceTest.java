package com.auth_service.auth_service.service;

import com.auth_service.auth_service.entity.User;
import com.auth_service.auth_service.enums.Role;
import com.auth_service.auth_service.repository.RegisterRepo;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RegisterServiceTest {

    @Mock
    private BCryptPasswordEncoder encoder;

    @Mock
    private RegisterRepo repo;

    @Mock
    private EmailService emailService;

    @Mock
    private OtpService otpService;

    @Mock
    private RedisService redisService;

    @InjectMocks
    private RegisterService registerService;

    @Test
    void alwaysAssignsUserRoleEvenIfEmailContainsAdmin() {
        User user = new User("secret123", "admin.test@example.com", "Test User", Role.ADMIN);
        when(repo.existsByEmail("admin.test@example.com")).thenReturn(false);
        when(otpService.otpService()).thenReturn("123456");
        when(encoder.encode("secret123")).thenReturn("$hashed$");

        String result = registerService.registerUser(user);

        assertNotNull(result);
        assertEquals(Role.USER, user.getRole());
        assertEquals("$hashed$", user.getPassword());
        verify(redisService).saveOtp("admin.test@example.com", "123456");
        verify(emailService).sendOtp("admin.test@example.com", "123456");
        verify(redisService).saveUser(eq("admin.test@example.com"), eq(user));
    }

    @Test
    void rejectsDuplicateEmail() {
        User user = new User("secret123", "dup@example.com", "Dup", Role.USER);
        when(repo.existsByEmail("dup@example.com")).thenReturn(true);

        assertThrows(IllegalStateException.class, () -> registerService.registerUser(user));
        verify(emailService, never()).sendOtp(anyString(), anyString());
    }
}
