package com.auth.authapi.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;

import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RateLimitServiceTest {

    @Mock
    private StringRedisTemplate redisTemplate;

    @InjectMocks
    private RateLimitService rateLimitService;

    @Test
    void isAllowedAcceptsAtLimitAndRejectsAboveLimitOrMissingResult() {
        when(redisTemplate.execute(any(RedisScript.class), anyList(), any(Object[].class)))
                .thenReturn(20L, 21L, null);

        assertTrue(rateLimitService.isAllowed("192.0.2.1"));
        assertFalse(rateLimitService.isAllowed("192.0.2.1"));
        assertFalse(rateLimitService.isAllowed("192.0.2.1"));

        verify(redisTemplate, org.mockito.Mockito.times(3)).execute(
                any(RedisScript.class),
                eq(List.of("rate_limit:192.0.2.1")),
                eq(new Object[]{"3600"})
        );
    }

    @Test
    void isEmailAllowedNormalizesEmailAndAcceptsOnlyOne() {
        when(redisTemplate.execute(any(RedisScript.class), anyList(), any(Object[].class)))
                .thenReturn(1L, 0L, null);

        assertTrue(rateLimitService.isEmailAllowed("  User@Example.COM "));
        assertFalse(rateLimitService.isEmailAllowed("  User@Example.COM "));
        assertFalse(rateLimitService.isEmailAllowed("  User@Example.COM "));

        verify(redisTemplate, org.mockito.Mockito.times(3)).execute(
                any(RedisScript.class),
                eq(List.of(
                        "rate_limit:email:user@example.com:cooldown",
                        "rate_limit:email:user@example.com"
                )),
                eq(new Object[]{"3600", "5", "60"})
        );
    }

    @Test
    void getIpRetryAfterSecondsReturnsNullForAbsentTtlAndClampsZeroTtl() {
        when(redisTemplate.getExpire("rate_limit:192.0.2.2", TimeUnit.SECONDS))
                .thenReturn(null, -1L, 0L, 15L);

        assertNull(rateLimitService.getIpRetryAfterSeconds("192.0.2.2"));
        assertNull(rateLimitService.getIpRetryAfterSeconds("192.0.2.2"));
        assertEquals(1L, rateLimitService.getIpRetryAfterSeconds("192.0.2.2"));
        assertEquals(15L, rateLimitService.getIpRetryAfterSeconds("192.0.2.2"));
    }
}
