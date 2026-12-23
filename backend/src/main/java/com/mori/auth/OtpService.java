package com.mori.auth;

import com.mori.common.AppException;
import com.mori.common.RateLimiter;
import com.mori.config.AppProperties;
import com.mori.security.HashUtil;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.List;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

@Service
public class OtpService {

    private static final SecureRandom RNG = new SecureRandom();

    private final StringRedisTemplate redis;
    private final RateLimiter rateLimiter;
    private final SmsSender smsSender;
    private final AppProperties.Otp cfg;

    public OtpService(StringRedisTemplate redis, RateLimiter rateLimiter, SmsSender smsSender,
                      AppProperties props) {
        this.redis = redis;
        this.rateLimiter = rateLimiter;
        this.smsSender = smsSender;
        this.cfg = props.otp();
    }

    public void request(String phone) {
        rateLimiter.hit("otp-request:" + phone, cfg.maxRequestsPerHour(), Duration.ofHours(1),
                "OTP_REQUEST_LIMIT");
        String code = cfg.devMode() ? cfg.devCode() : generateCode();
        redis.opsForValue().set(codeKey(phone), hash(phone, code), Duration.ofSeconds(cfg.ttlSeconds()));
        redis.delete(attemptsKey(phone));
        long minutes = Math.max(1, cfg.ttlSeconds() / 60);
        smsSender.send(phone, "Your MORI verification code is " + code
                + ". It expires in " + minutes + " minutes. Do not share it with anyone.");
    }

    public void verify(String phone, String code) {
        String stored = redis.opsForValue().get(codeKey(phone));
        if (stored == null) {
            throw AppException.badRequest("OTP_EXPIRED", "The verification code has expired. Request a new one.");
        }
        Long attempts = redis.opsForValue().increment(attemptsKey(phone));
        if (attempts != null && attempts == 1L) {
            redis.expire(attemptsKey(phone), Duration.ofSeconds(cfg.ttlSeconds()));
        }
        if (attempts != null && attempts > cfg.maxAttempts()) {
            redis.delete(List.of(codeKey(phone), attemptsKey(phone)));
            throw AppException.tooManyRequests("OTP_ATTEMPTS_EXCEEDED",
                    "Too many incorrect attempts. Request a new code.");
        }
        boolean matches = MessageDigest.isEqual(
                stored.getBytes(StandardCharsets.UTF_8),
                hash(phone, code).getBytes(StandardCharsets.UTF_8));
        if (!matches) {
            throw AppException.badRequest("OTP_INVALID", "The verification code is incorrect.");
        }
        redis.delete(List.of(codeKey(phone), attemptsKey(phone)));
    }

    private String generateCode() {
        int bound = (int) Math.pow(10, cfg.length());
        return String.format("%0" + cfg.length() + "d", RNG.nextInt(bound));
    }

    private static String hash(String phone, String code) {
        return HashUtil.sha256Hex(phone + ":" + code);
    }

    private static String codeKey(String phone) {
        return "otp:code:" + phone;
    }

    private static String attemptsKey(String phone) {
        return "otp:attempts:" + phone;
    }
}
