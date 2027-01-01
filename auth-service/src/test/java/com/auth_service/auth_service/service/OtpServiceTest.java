package com.auth_service.auth_service.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class OtpServiceTest {

    private final OtpService otpService = new OtpService();

    @Test
    void generatesSixDigitNumericOtp() {
        String otp = otpService.otpService();
        assertNotNull(otp);
        assertEquals(6, otp.length());
        assertTrue(otp.matches("\\d{6}"));
    }

    @Test
    void generatesOtpWithinValidRange() {
        for (int i = 0; i < 50; i++) {
            int value = Integer.parseInt(otpService.otpService());
            assertTrue(value >= 100000 && value <= 999999);
        }
    }
}
