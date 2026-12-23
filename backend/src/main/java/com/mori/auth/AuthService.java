package com.mori.auth;

import com.mori.auth.AuthDtos.AdminLoginRequest;
import com.mori.auth.AuthDtos.TokenResponse;
import com.mori.auth.AuthDtos.UserResponse;
import com.mori.auth.AuthDtos.VerifyOtpRequest;
import com.mori.common.AppException;
import com.mori.common.PhoneUtil;
import com.mori.common.RateLimiter;
import com.mori.config.AppProperties;
import com.mori.notification.DeviceTokenRepository;
import com.mori.security.HashUtil;
import com.mori.security.JwtService;
import com.mori.user.User;
import com.mori.user.UserRepository;
import com.mori.user.UserRole;
import com.mori.user.UserStatus;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private static final SecureRandom RNG = new SecureRandom();

    private final UserRepository users;
    private final RefreshTokenRepository refreshTokens;
    private final OtpService otpService;
    private final JwtService jwtService;
    private final PasswordEncoder passwordEncoder;
    private final RateLimiter rateLimiter;
    private final AppProperties props;
    private final DeviceTokenRepository deviceTokens;

    public AuthService(UserRepository users, RefreshTokenRepository refreshTokens, OtpService otpService,
                       JwtService jwtService, PasswordEncoder passwordEncoder, RateLimiter rateLimiter,
                       AppProperties props, DeviceTokenRepository deviceTokens) {
        this.users = users;
        this.refreshTokens = refreshTokens;
        this.otpService = otpService;
        this.jwtService = jwtService;
        this.passwordEncoder = passwordEncoder;
        this.rateLimiter = rateLimiter;
        this.props = props;
        this.deviceTokens = deviceTokens;
    }

    public void requestOtp(String rawPhone) {
        otpService.request(PhoneUtil.normalize(rawPhone));
    }

    /** Verifies the OTP and logs the customer in, registering the account on first use. */
    @Transactional
    public TokenResponse verifyOtp(VerifyOtpRequest req) {
        String phone = PhoneUtil.normalize(req.phone());
        User user = users.findByPhone(phone).orElse(null);
        if (user == null && !req.acceptTerms()) {
            throw AppException.badRequest("TERMS_NOT_ACCEPTED",
                    "You must accept the Terms and Privacy Policy to create an account");
        }
        otpService.verify(phone, req.code());
        if (user == null) {
            user = new User();
            user.setPhone(phone);
            user.setFullName(trimToNull(req.fullName()));
            user.setRole(UserRole.CUSTOMER);
            user.setStatus(UserStatus.ACTIVE);
            user.setTermsAcceptedAt(Instant.now());
        }
        assertActive(user);
        user.setLastLoginAt(Instant.now());
        user = users.save(user);
        return issueTokens(user, req.deviceId(), req.deviceName());
    }

    /** Email + password login for back-office roles (admin, outlet manager, outlet staff). */
    @Transactional
    public TokenResponse adminLogin(AdminLoginRequest req) {
        String email = req.email().trim().toLowerCase();
        rateLimiter.hit("admin-login:" + email, 10, Duration.ofMinutes(15), "LOGIN_RATE_LIMITED");
        User user = users.findByEmailIgnoreCase(email).orElse(null);
        boolean valid = user != null
                && user.getRole() != UserRole.CUSTOMER
                && user.getPasswordHash() != null
                && passwordEncoder.matches(req.password(), user.getPasswordHash());
        if (!valid) {
            throw AppException.unauthorized("INVALID_CREDENTIALS", "Email or password is incorrect");
        }
        assertActive(user);
        user.setLastLoginAt(Instant.now());
        user = users.save(user);
        String deviceId = req.deviceId() == null || req.deviceId().isBlank() ? "web" : req.deviceId();
        return issueTokens(user, deviceId, req.deviceName());
    }

    /** Rotates the refresh token. Reuse of a revoked token revokes every session of that user. */
    @Transactional(noRollbackFor = AppException.class)
    public TokenResponse refresh(String rawRefreshToken) {
        RefreshToken token = refreshTokens.findByTokenHash(HashUtil.sha256Hex(rawRefreshToken))
                .orElseThrow(() -> AppException.unauthorized("INVALID_REFRESH_TOKEN", "Refresh token is invalid"));
        Instant now = Instant.now();
        if (token.getRevokedAt() != null) {
            refreshTokens.revokeAllForUser(token.getUserId(), now);
            throw AppException.unauthorized("REFRESH_TOKEN_REUSED", "Session is no longer valid. Please log in again.");
        }
        if (token.getExpiresAt().isBefore(now)) {
            throw AppException.unauthorized("REFRESH_TOKEN_EXPIRED", "Session expired. Please log in again.");
        }
        User user = users.findById(token.getUserId())
                .orElseThrow(() -> AppException.unauthorized("INVALID_REFRESH_TOKEN", "Refresh token is invalid"));
        assertActive(user);
        token.setRevokedAt(now);
        refreshTokens.save(token);
        return issueTokens(user, token.getDeviceId(), token.getDeviceName());
    }

    @Transactional
    public void logout(String rawRefreshToken) {
        refreshTokens.findByTokenHash(HashUtil.sha256Hex(rawRefreshToken)).ifPresent(token -> {
            if (token.getRevokedAt() == null) {
                token.setRevokedAt(Instant.now());
                refreshTokens.save(token);
            }
            // A signed-out phone must stop receiving this customer's push notifications.
            deviceTokens.deleteByUserIdAndDeviceId(token.getUserId(), token.getDeviceId());
        });
    }

    private TokenResponse issueTokens(User user, String deviceId, String deviceName) {
        String accessToken = jwtService.generateAccessToken(user);
        byte[] bytes = new byte[32];
        RNG.nextBytes(bytes);
        String rawRefresh = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);

        RefreshToken token = new RefreshToken();
        token.setUserId(user.getId());
        token.setTokenHash(HashUtil.sha256Hex(rawRefresh));
        token.setDeviceId(deviceId);
        token.setDeviceName(deviceName);
        token.setExpiresAt(Instant.now().plusSeconds(props.jwt().refreshTtlSeconds()));
        refreshTokens.save(token);

        return new TokenResponse(accessToken, rawRefresh, "Bearer", props.jwt().accessTtlSeconds(),
                UserResponse.from(user));
    }

    private static void assertActive(User user) {
        if (user.getStatus() == UserStatus.LOCKED) {
            throw AppException.forbidden("ACCOUNT_LOCKED", "This account has been locked. Contact support.");
        }
        if (user.getStatus() == UserStatus.DELETED) {
            throw AppException.unauthorized("ACCOUNT_DELETED", "This account no longer exists");
        }
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
