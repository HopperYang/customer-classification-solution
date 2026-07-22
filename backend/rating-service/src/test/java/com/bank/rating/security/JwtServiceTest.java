package com.bank.rating.security;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class JwtServiceTest {

    private JwtService jwtService;

    @BeforeEach
    void setUp() {
        // HS256 需要足够长的 secret
        jwtService = new JwtService("test-secret-key-at-least-32-bytes-long!!", 3_600_000L);
    }

    @Test
    void token_carriesUserIdAndAuthorities() {
        String token = jwtService.generateToken(
                "u_maker", "maker", List.of(RatingAuthorities.MAKER, RatingAuthorities.VIEWER));

        assertEquals("maker", jwtService.extractUsername(token));
        assertEquals("u_maker", jwtService.extractUserId(token));
        assertEquals(List.of(RatingAuthorities.MAKER, RatingAuthorities.VIEWER),
                jwtService.extractAuthorities(token));
        assertTrue(jwtService.isValid(token));
    }
}
