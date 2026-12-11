package com.auth.authapi.service;

import com.auth.authapi.entity.RefreshToken;
import com.auth.authapi.entity.User;
import com.auth.authapi.exception.InvalidRefreshTokenException;
import com.auth.authapi.repository.RefreshTokenRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.Date;
import java.util.HexFormat;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RefreshTokenServiceTest {

    @Mock
    private RefreshTokenRepository refreshTokenRepo;

    @InjectMocks
    private RefreshTokenService refreshTokenService;

    @Test
    void generateRefreshTokenPersistsHashAndReturnsRawToken() throws Exception {
        User user = new User();
        long before = System.currentTimeMillis();

        String rawToken = refreshTokenService.generateRefreshToken(user);

        long after = System.currentTimeMillis();
        assertEquals(43, rawToken.length());
        assertTrue(rawToken.matches("[A-Za-z0-9_-]+"));
        ArgumentCaptor<RefreshToken> captor = ArgumentCaptor.forClass(RefreshToken.class);
        verify(refreshTokenRepo).save(captor.capture());
        RefreshToken saved = captor.getValue();
        assertEquals(hash(rawToken), saved.getTokenHash());
        assertSame(user, saved.getUser());
        assertNotNull(saved.getCreated_at());
        assertTrue(saved.getExpires_at().getTime() >= before + Duration.ofDays(7).toMillis());
        assertTrue(saved.getExpires_at().getTime() <= after + Duration.ofDays(7).toMillis());
    }

    @Test
    void revokeTokenSetsRevocationDateAndSavesToken() {
        RefreshToken token = new RefreshToken();

        refreshTokenService.revokeToken(token);

        assertNotNull(token.getRevoked_at());
        verify(refreshTokenRepo).save(token);
    }

    @Test
    void validateRefreshTokenAndLockedVariantReturnValidToken() throws Exception {
        String rawToken = "valid-refresh-token";
        RefreshToken token = refreshToken(new Date(System.currentTimeMillis() + 60_000), null);
        when(refreshTokenRepo.findByTokenHash(hash(rawToken))).thenReturn(Optional.of(token));
        when(refreshTokenRepo.findByTokenHashWithLock(hash(rawToken))).thenReturn(Optional.of(token));

        assertSame(token, refreshTokenService.validateRefreshToken(rawToken));
        assertSame(token, refreshTokenService.validateRefreshTokenWithLock(rawToken));
        verify(refreshTokenRepo).findByTokenHash(hash(rawToken));
        verify(refreshTokenRepo).findByTokenHashWithLock(hash(rawToken));
    }

    @Test
    void validateRefreshTokenRejectsMissingExpiredAndRevokedTokens() throws Exception {
        String missing = "missing-token";
        String expired = "expired-token";
        String revoked = "revoked-token";
        when(refreshTokenRepo.findByTokenHash(hash(missing))).thenReturn(Optional.empty());
        when(refreshTokenRepo.findByTokenHash(hash(expired)))
                .thenReturn(Optional.of(refreshToken(new Date(System.currentTimeMillis() - 1), null)));
        when(refreshTokenRepo.findByTokenHash(hash(revoked)))
                .thenReturn(Optional.of(refreshToken(
                        new Date(System.currentTimeMillis() + 60_000),
                        new Date()
                )));

        InvalidRefreshTokenException missingException = assertThrows(
                InvalidRefreshTokenException.class,
                () -> refreshTokenService.validateRefreshToken(missing)
        );
        InvalidRefreshTokenException expiredException = assertThrows(
                InvalidRefreshTokenException.class,
                () -> refreshTokenService.validateRefreshToken(expired)
        );
        InvalidRefreshTokenException revokedException = assertThrows(
                InvalidRefreshTokenException.class,
                () -> refreshTokenService.validateRefreshToken(revoked)
        );

        assertEquals("Invalid refresh token", missingException.getMessage());
        assertEquals("Refresh token has expired", expiredException.getMessage());
        assertEquals("Refresh token has been revoked", revokedException.getMessage());
    }

    @Test
    void validateRefreshTokenWithLockRejectsMissingToken() throws Exception {
        String rawToken = "missing-locked-token";
        when(refreshTokenRepo.findByTokenHashWithLock(hash(rawToken))).thenReturn(Optional.empty());

        InvalidRefreshTokenException exception = assertThrows(
                InvalidRefreshTokenException.class,
                () -> refreshTokenService.validateRefreshTokenWithLock(rawToken)
        );

        assertEquals("Invalid refresh token", exception.getMessage());
    }

    @Test
    void validateRefreshTokenWithLockRejectsExpiredAndRevokedTokens() throws Exception {
        String expiredRawToken = "expired-locked-token";
        String revokedRawToken = "revoked-locked-token";
        when(refreshTokenRepo.findByTokenHashWithLock(hash(expiredRawToken)))
                .thenReturn(Optional.of(refreshToken(
                        new Date(System.currentTimeMillis() - 1),
                        null
                )));
        when(refreshTokenRepo.findByTokenHashWithLock(hash(revokedRawToken)))
                .thenReturn(Optional.of(refreshToken(
                        new Date(System.currentTimeMillis() + 60_000),
                        new Date()
                )));

        InvalidRefreshTokenException expired = assertThrows(
                InvalidRefreshTokenException.class,
                () -> refreshTokenService.validateRefreshTokenWithLock(expiredRawToken)
        );
        InvalidRefreshTokenException revoked = assertThrows(
                InvalidRefreshTokenException.class,
                () -> refreshTokenService.validateRefreshTokenWithLock(revokedRawToken)
        );

        assertEquals("Refresh token has expired", expired.getMessage());
        assertEquals("Refresh token has been revoked", revoked.getMessage());
    }

    @Test
    void revokeAllUserTokensPassesUserIdAndTimestampToRepository() {
        User user = new User();
        user.setId(42L);
        long before = System.currentTimeMillis();

        refreshTokenService.revokeAllUserTokens(user);

        ArgumentCaptor<Date> timestamp = ArgumentCaptor.forClass(Date.class);
        verify(refreshTokenRepo).revokeAllByUserId(org.mockito.ArgumentMatchers.eq(42L), timestamp.capture());
        assertTrue(timestamp.getValue().getTime() >= before);
    }

    private RefreshToken refreshToken(Date expiresAt, Date revokedAt) {
        RefreshToken token = new RefreshToken();
        token.setExpires_at(expiresAt);
        token.setRevoked_at(revokedAt);
        return token;
    }

    private String hash(String rawToken) throws Exception {
        byte[] bytes = MessageDigest.getInstance("SHA-256")
                .digest(rawToken.getBytes(StandardCharsets.UTF_8));
        return HexFormat.of().formatHex(bytes);
    }
}
