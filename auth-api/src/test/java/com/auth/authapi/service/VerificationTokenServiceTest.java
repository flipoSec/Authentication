package com.auth.authapi.service;

import com.auth.authapi.entity.User;
import com.auth.authapi.entity.VerificationToken;
import com.auth.authapi.repository.VerificationTokenRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class VerificationTokenServiceTest {

    @Mock
    private VerificationTokenRepository tokenRepo;

    @InjectMocks
    private VerificationTokenService tokenService;

    @Test
    void createVerificationTokenPersistsHashedTokenAndReturnsRawToken() throws Exception {
        User user = new User();
        long before = System.currentTimeMillis();

        String rawToken = tokenService.createVerificationToken(user);

        long after = System.currentTimeMillis();
        assertEquals(43, rawToken.length());
        assertTrue(rawToken.matches("[A-Za-z0-9_-]+"));
        ArgumentCaptor<VerificationToken> captor = ArgumentCaptor.forClass(VerificationToken.class);
        verify(tokenRepo).save(captor.capture());
        VerificationToken saved = captor.getValue();
        assertEquals(hash(rawToken), saved.getTokenHash());
        assertSame(user, saved.getUser());
        assertFalse(saved.isUsed());
        assertTrue(saved.getExpiryDate().getTime() >= before + Duration.ofMinutes(15).toMillis());
        assertTrue(saved.getExpiryDate().getTime() <= after + Duration.ofMinutes(15).toMillis());
    }

    @Test
    void validateVerificationTokenReturnsUnusedUnexpiredToken() throws Exception {
        String rawToken = "raw-token";
        VerificationToken token = token(new Date(System.currentTimeMillis() + 60_000), false);
        when(tokenRepo.findByTokenHash(hash(rawToken))).thenReturn(Optional.of(token));

        assertSame(token, tokenService.validateVerificationToken(rawToken));
    }

    @Test
    void validateVerificationTokenRejectsMissingUsedAndExpiredTokens() throws Exception {
        String missingToken = "missing";
        String usedRawToken = "used";
        String expiredRawToken = "expired";
        when(tokenRepo.findByTokenHash(hash(missingToken))).thenReturn(Optional.empty());
        when(tokenRepo.findByTokenHash(hash(usedRawToken)))
                .thenReturn(Optional.of(token(new Date(System.currentTimeMillis() + 60_000), true)));
        when(tokenRepo.findByTokenHash(hash(expiredRawToken)))
                .thenReturn(Optional.of(token(new Date(System.currentTimeMillis() - 1), false)));

        ResponseStatusException missing = assertThrows(
                ResponseStatusException.class,
                () -> tokenService.validateVerificationToken(missingToken)
        );
        ResponseStatusException used = assertThrows(
                ResponseStatusException.class,
                () -> tokenService.validateVerificationToken(usedRawToken)
        );
        ResponseStatusException expired = assertThrows(
                ResponseStatusException.class,
                () -> tokenService.validateVerificationToken(expiredRawToken)
        );

        assertEquals(HttpStatus.BAD_REQUEST, missing.getStatusCode());
        assertEquals("Invalid verification token", missing.getReason());
        assertEquals("Verification token already used", used.getReason());
        assertEquals("Verification token expired", expired.getReason());
    }

    @Test
    void markTokenAsUsedChangesStateAndPersistsToken() {
        VerificationToken token = token(new Date(), false);

        tokenService.markTokenAsUsed(token);

        assertTrue(token.isUsed());
        verify(tokenRepo).save(token);
    }

    @Test
    void invalidatePreviousTokensMarksAndSavesAllUserTokens() {
        User user = new User();
        VerificationToken first = token(new Date(), false);
        VerificationToken second = token(new Date(), false);
        when(tokenRepo.findByUser(user)).thenReturn(List.of(first, second));

        tokenService.invalidatePreviousTokens(user);

        assertTrue(first.isUsed());
        assertTrue(second.isUsed());
        verify(tokenRepo).saveAll(List.of(first, second));
    }

    private VerificationToken token(Date expiry, boolean used) {
        VerificationToken token = new VerificationToken();
        token.setExpiryDate(expiry);
        token.setUsed(used);
        return token;
    }

    private String hash(String rawToken) throws Exception {
        byte[] bytes = MessageDigest.getInstance("SHA-256")
                .digest(rawToken.getBytes(StandardCharsets.UTF_8));
        return Base64.getEncoder().encodeToString(bytes);
    }
}
