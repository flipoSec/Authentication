package com.auth.authapi.service;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;

@Service
public class RateLimitService {

    @Autowired
    private StringRedisTemplate redisTemplate;

    public boolean isAllowed(String ipAddress) {

        String key = "rate_limit:" + ipAddress;
        Long requests = redisTemplate.opsForValue().increment(key);
        if (requests == 1) {
            redisTemplate.expire(key, Duration.ofHours(1));
        }
        return requests <= 20;
    }


    public boolean isEmailAllowed(String email) {

        String normalizedEmail = email.trim().toLowerCase();
        String cooldownKey = "rate_limit:email:" + normalizedEmail + ":cooldown";
        String hourlyKey = "rate_limit:email:" + normalizedEmail;

        Boolean cooldownExists = redisTemplate.hasKey(cooldownKey);
        if (Boolean.TRUE.equals(cooldownExists)) {
            return false;
        }

        Long requests = redisTemplate.opsForValue().increment(hourlyKey);
        if (requests == 1) {
            redisTemplate.expire(hourlyKey, Duration.ofHours(1));
        }
        if (requests > 5) {
            return false;
        }

        redisTemplate.opsForValue().set(
                cooldownKey,
                "1",
                Duration.ofSeconds(60)
        );
        return true;
    }
}
