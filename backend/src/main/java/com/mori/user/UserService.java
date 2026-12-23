package com.mori.user;

import com.mori.auth.AuthDtos.SessionResponse;
import com.mori.auth.AuthDtos.UpdateProfileRequest;
import com.mori.auth.AuthDtos.UserResponse;
import com.mori.auth.RefreshTokenRepository;
import com.mori.common.AppException;
import com.mori.notification.DeviceTokenRepository;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserService {

    private final UserRepository users;
    private final RefreshTokenRepository refreshTokens;
    private final DeviceTokenRepository deviceTokens;

    public UserService(UserRepository users, RefreshTokenRepository refreshTokens,
                       DeviceTokenRepository deviceTokens) {
        this.deviceTokens = deviceTokens;
        this.users = users;
        this.refreshTokens = refreshTokens;
    }

    @Transactional(readOnly = true)
    public UserResponse getProfile(UUID userId) {
        return UserResponse.from(load(userId));
    }

    @Transactional
    public UserResponse updateProfile(UUID userId, UpdateProfileRequest req) {
        User user = load(userId);
        if (req.fullName() != null) {
            user.setFullName(req.fullName().trim());
        }
        if (req.email() != null) {
            String email = req.email().trim().toLowerCase();
            if (users.existsByEmailIgnoreCaseAndIdNot(email, userId)) {
                throw AppException.conflict("EMAIL_IN_USE", "This email is already used by another account");
            }
            user.setEmail(email);
        }
        if (req.dateOfBirth() != null) {
            user.setDateOfBirth(req.dateOfBirth());
        }
        if (req.gender() != null) {
            user.setGender(req.gender());
        }
        if (req.preferredLanguage() != null) {
            user.setPreferredLanguage(req.preferredLanguage());
        }
        if (req.profileImageUrl() != null) {
            user.setProfileImageUrl(req.profileImageUrl());
        }
        return UserResponse.from(users.save(user));
    }

    /** Soft-deletes the account, frees the phone number and email, and revokes every session. */
    @Transactional
    public void deleteAccount(UUID userId) {
        User user = load(userId);
        Instant now = Instant.now();
        user.setStatus(UserStatus.DELETED);
        user.setDeletedAt(now);
        user.setPhone("DEL-" + user.getId().toString().replace("-", "").substring(0, 20));
        user.setEmail(null);
        user.setPasswordHash(null);
        users.save(user);
        refreshTokens.revokeAllForUser(userId, now);
        deviceTokens.deleteByUserId(userId);
    }

    @Transactional(readOnly = true)
    public List<SessionResponse> listSessions(UUID userId) {
        return refreshTokens
                .findByUserIdAndRevokedAtIsNullAndExpiresAtAfterOrderByCreatedAtDesc(userId, Instant.now())
                .stream()
                .map(t -> new SessionResponse(t.getId(), t.getDeviceId(), t.getDeviceName(),
                        t.getCreatedAt(), t.getExpiresAt()))
                .toList();
    }

    @Transactional
    public void revokeSession(UUID userId, UUID sessionId) {
        var token = refreshTokens.findByIdAndUserId(sessionId, userId)
                .orElseThrow(() -> AppException.notFound("SESSION_NOT_FOUND", "Session not found"));
        if (token.getRevokedAt() == null) {
            token.setRevokedAt(Instant.now());
            refreshTokens.save(token);
        }
        deviceTokens.deleteByUserIdAndDeviceId(userId, token.getDeviceId());
    }

    private User load(UUID userId) {
        User user = users.findById(userId)
                .orElseThrow(() -> AppException.notFound("USER_NOT_FOUND", "Account not found"));
        if (user.getStatus() != UserStatus.ACTIVE) {
            throw AppException.unauthorized("ACCOUNT_INACTIVE", "This account is not active");
        }
        return user;
    }
}
