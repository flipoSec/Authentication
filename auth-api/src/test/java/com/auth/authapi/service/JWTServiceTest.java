package com.auth.authapi.service;

import com.auth.authapi.entity.User;
import com.auth.authapi.enums.Role;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Base64;
import java.util.Date;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JWTServiceTest {

    private static final String EMAIL = "user@example.com";
    private JWTService jwtService;

    @BeforeEach
    void setUp() {
        jwtService = new JWTService();
        ReflectionTestUtils.setField(
                jwtService,
                "secretKey",
                Base64.getEncoder().encodeToString(new byte[64])
        );
    }

    @Test
    void signingKeyAndTokenClaimsAreProducedFromConfiguredSecret() {
        Date beforeGeneration = new Date();
        String token = jwtService.generateToken(EMAIL, 4);
        Date afterGeneration = new Date();

        assertNotNull(jwtService.getSigningKey());
        assertEquals(EMAIL, jwtService.extractEmail(token));
        assertEquals(4, jwtService.extractTokenVersion(token));
        assertNotNull(jwtService.extractJti(token));
        Date expiration = jwtService.extractExpiration(token);
        assertTrue(expiration.after(beforeGeneration));
        assertTrue(expiration.before(new Date(afterGeneration.getTime() + 16 * 60 * 1000L)));
    }

    @Test
    void validateTokenRequiresMatchingEmailAndEnabledUser() {
        String token = jwtService.generateToken(EMAIL, 1);
        User user = new User();
        user.setEmail(EMAIL);
        user.setPassword("password-hash");
        user.setRole(Role.USER);
        user.setTokenVersion(1);
        user.setEnabled(true);
        CustomUserDetails matchingUser = new CustomUserDetails(user);

        assertTrue(jwtService.validateToken(token, matchingUser));

        user.setEmail("another@example.com");
        assertFalse(jwtService.validateToken(token, new CustomUserDetails(user)));

        user.setEmail(EMAIL);
        user.setEnabled(false);
        assertFalse(jwtService.validateToken(token, new CustomUserDetails(user)));
    }

    @Test
    void validateTokenRejectsOutdatedTokenVersion() {
        String token = jwtService.generateToken(EMAIL, 1);
        User user = new User();
        user.setEmail(EMAIL);
        user.setPassword("password-hash");
        user.setRole(Role.USER);
        user.setTokenVersion(2);
        user.setEnabled(true);

        assertFalse(jwtService.validateToken(token, new CustomUserDetails(user)));
    }

    @Test
    void validateTokenReturnsFalseForMalformedToken() {
        User user = new User();
        user.setEmail(EMAIL);
        user.setRole(Role.USER);

        assertFalse(jwtService.validateToken("not-a-jwt", new CustomUserDetails(user)));
    }
}
