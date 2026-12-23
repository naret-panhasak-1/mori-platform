package com.mori.common;

import java.time.Duration;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/** Fixed-window counter rate limiter backed by Redis. */
@Component
public class RateLimiter {

    private final StringRedisTemplate redis;

    public RateLimiter(StringRedisTemplate redis) {
        this.redis = redis;
    }

    public void hit(String key, int max, Duration window, String errorCode) {
        String redisKey = "rl:" + key;
        Long count = redis.opsForValue().increment(redisKey);
        if (count != null && count == 1L) {
            redis.expire(redisKey, window);
        }
        if (count != null && count > max) {
            throw AppException.tooManyRequests(errorCode, "Too many attempts. Please try again later.");
        }
    }
}
