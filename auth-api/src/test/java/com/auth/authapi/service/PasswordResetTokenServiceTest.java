package com.auth.authapi.service;

import com.auth.authapi.entity.PasswordResetToken;
import com.auth.authapi.repository.PasswordResetTokenRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.Date;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PasswordResetTokenServiceTest {

    @Mock
    private PasswordResetTokenRepository tokenRepo;

    @InjectMocks
    private PasswordResetTokenService tokenService;

    @Test
    void validatesUnexpiredTokenByHashedValueUsingLockedLookup() throws Exception {
        String rawToken = "raw-reset-token";
        PasswordResetToken token = token(new Date(System.currentTimeMillis() + 60_000), false);
        when(tokenRepo.findByTokenHashWithLock(hash(rawToken))).thenReturn(Optional.of(token));

        assertSame(token, tokenService.validatePasswordResetTokenWithLock(rawToken));
        verify(tokenRepo).findByTokenHashWithLock(hash(rawToken));
    }

    @Test
    void rejectsMissingExpiredAndUsedTokensWithSameBadRequest() throws Exception {
        String missingToken = "missing-token";
        String expiredRawToken = "expired-token";
        String usedRawToken = "used-token";
        when(tokenRepo.findByTokenHashWithLock(hash(missingToken))).thenReturn(Optional.empty());
        when(tokenRepo.findByTokenHashWithLock(hash(expiredRawToken)))
                .thenReturn(Optional.of(token(new Date(System.currentTimeMillis() - 1), false)));
        when(tokenRepo.findByTokenHashWithLock(hash(usedRawToken)))
                .thenReturn(Optional.of(token(new Date(System.currentTimeMillis() + 60_000), true)));

        ResponseStatusException missing = assertThrows(
                ResponseStatusException.class,
                () -> tokenService.validatePasswordResetTokenWithLock(missingToken)
        );
        ResponseStatusException expired = assertThrows(
                ResponseStatusException.class,
                () -> tokenService.validatePasswordResetTokenWithLock(expiredRawToken)
        );
        ResponseStatusException used = assertThrows(
                ResponseStatusException.class,
                () -> tokenService.validatePasswordResetTokenWithLock(usedRawToken)
        );

        assertEquals(HttpStatus.BAD_REQUEST, missing.getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST, expired.getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST, used.getStatusCode());
        assertEquals("Invalid or expired password reset token", missing.getReason());
        assertEquals(missing.getReason(), expired.getReason());
        assertEquals(missing.getReason(), used.getReason());
    }

    @Test
    void consumingTokenPersistsUsedStateAndPreventsReuse() throws Exception {
        String rawToken = "single-use-token";
        PasswordResetToken token = token(new Date(System.currentTimeMillis() + 60_000), false);
        when(tokenRepo.findByTokenHashWithLock(hash(rawToken))).thenReturn(Optional.of(token));

        tokenService.markTokenAsUsed(token);

        assertTrue(token.isUsed());
        verify(tokenRepo).save(token);
        assertThrows(
                ResponseStatusException.class,
                () -> tokenService.validatePasswordResetTokenWithLock(rawToken)
        );
    }

    private PasswordResetToken token(Date expiry, boolean used) {
        PasswordResetToken token = new PasswordResetToken();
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
