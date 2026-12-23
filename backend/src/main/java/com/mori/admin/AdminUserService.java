package com.mori.admin;

import com.mori.admin.AdminDtos.AdminUserDto;
import com.mori.admin.AdminDtos.CreateStaffRequest;
import com.mori.admin.AdminDtos.UpdateStaffRequest;
import com.mori.audit.AuditService;
import com.mori.auth.RefreshTokenRepository;
import com.mori.common.AppException;
import com.mori.common.PageResponse;
import com.mori.user.RolePermissions;
import com.mori.user.User;
import com.mori.user.UserRepository;
import com.mori.user.UserRole;
import com.mori.user.UserStatus;
import jakarta.persistence.criteria.Predicate;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Back-office accounts (everyone who is not a customer). Restricted to SUPER_ADMIN at the controller. */
@Service
public class AdminUserService {

    private final UserRepository users;
    private final RefreshTokenRepository refreshTokens;
    private final PasswordEncoder passwordEncoder;
    private final AuditService audit;

    public AdminUserService(UserRepository users, RefreshTokenRepository refreshTokens,
                            PasswordEncoder passwordEncoder, AuditService audit) {
        this.users = users;
        this.refreshTokens = refreshTokens;
        this.passwordEncoder = passwordEncoder;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public PageResponse<AdminUserDto> list(String q, UserRole role, int page, int size) {
        Specification<User> spec = (root, query, cb) -> {
            List<Predicate> ps = new ArrayList<>();
            ps.add(cb.notEqual(root.get("role"), UserRole.CUSTOMER));
            ps.add(cb.notEqual(root.get("status"), UserStatus.DELETED));
            if (role != null) {
                ps.add(cb.equal(root.get("role"), role));
            }
            if (q != null && !q.isBlank()) {
                String like = "%" + q.trim().toLowerCase() + "%";
                ps.add(cb.or(cb.like(cb.lower(root.get("email")), like), cb.like(cb.lower(root.get("fullName")), like)));
            }
            return cb.and(ps.toArray(new Predicate[0]));
        };
        var result = users.findAll(spec, PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100),
                Sort.by("fullName")));
        return PageResponse.of(result, AdminUserService::toDto);
    }

    @Transactional
    public AdminUserDto create(UUID actor, CreateStaffRequest req) {
        if (req.role() == UserRole.CUSTOMER) {
            throw AppException.badRequest("INVALID_ROLE", "Back-office users cannot have the CUSTOMER role");
        }
        PasswordPolicy.validate(req.password());
        String email = req.email().trim().toLowerCase();
        if (users.existsByEmailIgnoreCase(email)) {
            throw AppException.conflict("EMAIL_IN_USE", "This email is already used by another account");
        }
        User u = new User();
        u.setPermissions(permissionsFor(req.role(), req.permissions()));
        u.setEmail(email);
        u.setFullName(req.fullName().trim());
        u.setRole(req.role());
        u.setStatus(UserStatus.ACTIVE);
        u.setPasswordHash(passwordEncoder.encode(req.password()));
        u.setTermsAcceptedAt(Instant.now());
        u = users.save(u);
        audit.record(actor, "STAFF_CREATE", "User", u.getId(), null, audit.snapshot(u));
        return toDto(u);
    }

    @Transactional
    public AdminUserDto update(UUID actor, UUID id, UpdateStaffRequest req) {
        User u = staff(id);
        Map<String, Object> before = audit.snapshot(u);
        if (req.role() != null && req.role() != u.getRole()) {
            if (id.equals(actor)) {
                throw AppException.conflict("CANNOT_CHANGE_OWN_ROLE", "You cannot change your own role");
            }
            if (req.role() == UserRole.CUSTOMER) {
                throw AppException.badRequest("INVALID_ROLE", "Back-office users cannot have the CUSTOMER role");
            }
            u.setRole(req.role());
        }
        if (req.permissions() != null) {
            u.setPermissions(permissionsFor(u.getRole(), req.permissions()));
        }
        if (req.fullName() != null && !req.fullName().isBlank()) {
            u.setFullName(req.fullName().trim());
        }
        u = users.save(u);
        audit.record(actor, "STAFF_UPDATE", "User", id, before, audit.snapshot(u));
        return toDto(u);
    }

    @Transactional
    public AdminUserDto setStatus(UUID actor, UUID id, UserStatus status) {
        if (status == UserStatus.DELETED) {
            throw AppException.badRequest("INVALID_STATUS", "Use ACTIVE or LOCKED");
        }
        if (id.equals(actor)) {
            throw AppException.conflict("CANNOT_CHANGE_OWN_STATUS", "You cannot lock your own account");
        }
        User u = staff(id);
        Map<String, Object> before = audit.snapshot(u);
        u.setStatus(status);
        u = users.save(u);
        if (status == UserStatus.LOCKED) {
            refreshTokens.revokeAllForUser(id, Instant.now());
        }
        audit.record(actor, status == UserStatus.LOCKED ? "STAFF_LOCK" : "STAFF_UNLOCK", "User", id, before,
                audit.snapshot(u));
        return toDto(u);
    }

    @Transactional
    public void resetPassword(UUID actor, UUID id, String newPassword) {
        PasswordPolicy.validate(newPassword);
        User u = staff(id);
        u.setPasswordHash(passwordEncoder.encode(newPassword));
        users.save(u);
        refreshTokens.revokeAllForUser(id, Instant.now());
        audit.record(actor, "STAFF_PASSWORD_RESET", "User", id, null, Map.of("sessionsRevoked", true));
    }

    private User staff(UUID id) {
        return users.findById(id).filter(u -> u.getRole() != UserRole.CUSTOMER && u.getStatus() != UserStatus.DELETED)
                .orElseThrow(() -> AppException.notFound("USER_NOT_FOUND", "User not found"));
    }

    /** Validates the requested permission names. Empty or null means "use the role defaults" (stored as null). */
    private static String permissionsFor(UserRole role, java.util.List<String> requested) {
        if (!RolePermissions.isValid(requested)) {
            throw AppException.badRequest("INVALID_PERMISSION", "Unknown permission name");
        }
        if (role == UserRole.SUPER_ADMIN) {
            return null;
        }
        return RolePermissions.serialize(requested);
    }

    private static AdminUserDto toDto(User u) {
        return new AdminUserDto(u.getId(), u.getEmail(), u.getFullName(), u.getRole(), u.getStatus(),
                u.getLastLoginAt(), u.getCreatedAt(),
                RolePermissions.names(RolePermissions.resolve(u.getRole(), u.getPermissions())),
                u.getPermissions() != null && !u.getPermissions().isBlank());
    }
}
