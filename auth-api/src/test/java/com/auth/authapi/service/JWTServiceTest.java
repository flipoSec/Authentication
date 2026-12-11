package com.auth.authapi.service;

import com.auth.authapi.entity.User;
import com.auth.authapi.enums.Role;
import io.jsonwebtoken.Jwts;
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

    @Test
    void validateTokenRejectsExpiredToken() {
        User user = userWithVersion(1);
        Date now = new Date();
        String expiredToken = Jwts.builder()
                .subject(EMAIL)
                .id("expired-jti")
                .claim("tokenVersion", 1)
                .issuedAt(new Date(now.getTime() - 120_000))
                .expiration(new Date(now.getTime() - 60_000))
                .signWith(jwtService.getSigningKey())
                .compact();

        assertFalse(jwtService.validateToken(expiredToken, new CustomUserDetails(user)));
    }

    @Test
    void validateTokenRejectsWrongSignatureAndMissingVersionClaim() {
        User user = userWithVersion(1);
        byte[] wrongSecret = new byte[64];
        wrongSecret[0] = 1;
        String wrongSignatureToken = Jwts.builder()
                .subject(EMAIL)
                .id("wrong-signature")
                .claim("tokenVersion", 1)
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + 60_000))
                .signWith(Keys.hmacShaKeyFor(wrongSecret))
                .compact();
        String missingVersionToken = Jwts.builder()
                .subject(EMAIL)
                .id("missing-version")
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + 60_000))
                .signWith(jwtService.getSigningKey())
                .compact();
        CustomUserDetails details = new CustomUserDetails(user);

        assertFalse(jwtService.validateToken(wrongSignatureToken, details));
        assertFalse(jwtService.validateToken(missingVersionToken, details));
    }

    private User userWithVersion(int version) {
        User user = new User();
        user.setEmail(EMAIL);
        user.setPassword("password-hash");
        user.setRole(Role.USER);
        user.setTokenVersion(version);
        user.setEnabled(true);
        return user;
    }
}
