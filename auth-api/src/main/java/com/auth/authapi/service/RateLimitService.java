package com.auth.authapi.service;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

@Service
public class RateLimitService {

    @Autowired
    private StringRedisTemplate redisTemplate;

    public boolean isAllowed(String ipAddress) {

        String key = "rate_limit:" + ipAddress;

        Long requests = redisTemplate.execute(
                IP_RATE_LIMIT_SCRIPT,
                List.of(key),
                "3600"
        );

        return requests != null && requests <= 20;
    }

    public boolean isEmailAllowed(String email) {

        String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);

        String cooldownKey = "rate_limit:email:" + normalizedEmail + ":cooldown";
        String hourlyKey = "rate_limit:email:" + normalizedEmail;

        Long result = redisTemplate.execute(
                EMAIL_RATE_LIMIT_SCRIPT,
                List.of(cooldownKey, hourlyKey),
                "3600",
                "5",
                "60"
        );
        return result != null && result == 1;
    }

    private static final DefaultRedisScript<Long> IP_RATE_LIMIT_SCRIPT =
            new DefaultRedisScript<>(
                    """
                    local requests = redis.call('INCR', KEYS[1])

                    if requests == 1 then
                        redis.call('EXPIRE', KEYS[1], ARGV[1])
                    end

                    return requests
                    """,
                    Long.class
            );

    private static final DefaultRedisScript<Long> EMAIL_RATE_LIMIT_SCRIPT =
            new DefaultRedisScript<>(
                    """
                    if redis.call('EXISTS', KEYS[1]) == 1 then
                        return 0
                    end

                    local requests = redis.call('INCR', KEYS[2])

                    if requests == 1 then
                        redis.call('EXPIRE', KEYS[2], ARGV[1])
                    end

                    if requests > tonumber(ARGV[2]) then
                        return 0
                    end

                    redis.call('SET', KEYS[1], '1', 'EX', ARGV[3])

                    return 1
                    """,
                    Long.class
            );

    public Long getIpRetryAfterSeconds(String ipAddress) {

        String key = "rate_limit:" + ipAddress;

        Long ttl = redisTemplate.getExpire(key, TimeUnit.SECONDS);

        if (ttl == null || ttl < 0) {
            return null;
        }

        return Math.max(1L, ttl);
    }

    public boolean isPasswordResetEmailAllowed(String email) {

        String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);

        String cooldownKey =
                "rate_limit:password_reset:email:" + normalizedEmail + ":cooldown";

        String hourlyKey =
                "rate_limit:password_reset:email:" + normalizedEmail;

        Long result = redisTemplate.execute(
                EMAIL_RATE_LIMIT_SCRIPT,
                List.of(cooldownKey, hourlyKey),
                "3600",
                "5",
                "60"
        );

        return result != null && result == 1;
    }
}