package com.mori.config;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "mori")
public record AppProperties(Jwt jwt, Otp otp, Cors cors, BootstrapAdmin bootstrapAdmin, Payment payment) {

    public record Jwt(String secret, long accessTtlSeconds, long refreshTtlSeconds) {
    }

    public record Otp(int length, long ttlSeconds, int maxAttempts, int maxRequestsPerHour,
                      boolean devMode, String devCode) {
    }

    public record Cors(List<String> allowedOrigins) {
    }

    public record BootstrapAdmin(String email, String password, String fullName) {
    }

    public record Payment(String provider, String webhookSecret, boolean mockEnabled) {
    }
}
