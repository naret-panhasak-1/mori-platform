package com.mori.auth;

import com.mori.user.User;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public final class AuthDtos {

    private AuthDtos() {
    }

    public record RequestOtpRequest(@NotBlank String phone) {
    }

    public record VerifyOtpRequest(
            @NotBlank String phone,
            @NotBlank @Pattern(regexp = "\\d{4,8}", message = "must be 4 to 8 digits") String code,
            @NotBlank @Size(max = 100) String deviceId,
            @Size(max = 150) String deviceName,
            @Size(max = 100) String fullName,
            boolean acceptTerms) {
    }

    public record AdminLoginRequest(
            @NotBlank @Email String email,
            @NotBlank String password,
            @Size(max = 100) String deviceId,
            @Size(max = 150) String deviceName) {
    }

    public record RefreshRequest(@NotBlank String refreshToken) {
    }

    public record LogoutRequest(@NotBlank String refreshToken) {
    }

    public record MessageResponse(String message) {
    }

    public record UpdateProfileRequest(
            @Size(max = 100) String fullName,
            @Email @Size(max = 255) String email,
            @Past LocalDate dateOfBirth,
            @Pattern(regexp = "MALE|FEMALE|OTHER", message = "must be MALE, FEMALE or OTHER") String gender,
            @Pattern(regexp = "en|km", message = "must be en or km") String preferredLanguage,
            @Size(max = 500) String profileImageUrl) {
    }

    public record SessionResponse(UUID id, String deviceId, String deviceName, Instant createdAt,
                                  Instant expiresAt) {
    }

    public record UserResponse(UUID id, String phone, String email, String fullName, LocalDate dateOfBirth,
                               String gender, String preferredLanguage, String profileImageUrl,
                               String marketCode, String role, String status) {

        public static UserResponse from(User u) {
            return new UserResponse(u.getId(), u.getPhone(), u.getEmail(), u.getFullName(),
                    u.getDateOfBirth(), u.getGender(), u.getPreferredLanguage(), u.getProfileImageUrl(),
                    u.getMarketCode(), u.getRole().name(), u.getStatus().name());
        }
    }

    public record TokenResponse(String accessToken, String refreshToken, String tokenType, long expiresIn,
                                UserResponse user) {
    }
}
