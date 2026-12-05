package com.auth.authapi.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;
import java.util.Date;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RedisServiceTest {

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private ValueOperations<String, String> valueOperations;

    @InjectMocks
    private RedisService redisService;

    @Test
    void revokeTokenStoresActiveTokenUntilExpiration() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        Date expiration = new Date(System.currentTimeMillis() + 30_000);

        redisService.revokeToken("token-id", expiration);

        ArgumentCaptor<Duration> ttl = ArgumentCaptor.forClass(Duration.class);
        verify(valueOperations).set(org.mockito.ArgumentMatchers.eq("revoked:token-id"),
                org.mockito.ArgumentMatchers.eq("true"), ttl.capture());
        assertTrue(ttl.getValue().toMillis() > 0);
        assertTrue(ttl.getValue().toMillis() <= 30_000);
    }

    @Test
    void revokeTokenDoesNothingForAlreadyExpiredToken() {
        redisService.revokeToken("expired-token", new Date(System.currentTimeMillis() - 1));

        verify(redisTemplate, never()).opsForValue();
    }

    @Test
    void isTokenRevokedTreatsOnlyTrueAsRevoked() {
        when(redisTemplate.hasKey("revoked:revoked-token")).thenReturn(true);
        when(redisTemplate.hasKey("revoked:active-token")).thenReturn(false);
        when(redisTemplate.hasKey("revoked:missing-token")).thenReturn(null);

        assertTrue(redisService.isTokenRevoked("revoked-token"));
        assertFalse(redisService.isTokenRevoked("active-token"));
        assertFalse(redisService.isTokenRevoked("missing-token"));
    }
}
