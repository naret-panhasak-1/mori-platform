package com.mori.admin;

import com.mori.admin.AdminDtos.CustomerDetail;
import com.mori.admin.AdminDtos.CustomerListItem;
import com.mori.admin.AdminDtos.CustomerStatusRequest;
import com.mori.admin.AdminDtos.LoyaltyAdjustmentRequest;
import com.mori.audit.AuditService;
import com.mori.auth.RefreshTokenRepository;
import com.mori.common.AppException;
import com.mori.common.PageResponse;
import com.mori.loyalty.LedgerType;
import com.mori.loyalty.LoyaltyService;
import com.mori.membership.MembershipService;
import com.mori.notification.NotificationCategory;
import com.mori.notification.NotificationService;
import com.mori.order.OrderService;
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
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AdminCustomerService {

    private final UserRepository users;
    private final RefreshTokenRepository refreshTokens;
    private final LoyaltyService loyalty;
    private final MembershipService membership;
    private final OrderService orders;
    private final NotificationService notifications;
    private final AuditService audit;

    public AdminCustomerService(UserRepository users, RefreshTokenRepository refreshTokens, LoyaltyService loyalty,
                                MembershipService membership, OrderService orders,
                                NotificationService notifications, AuditService audit) {
        this.users = users;
        this.refreshTokens = refreshTokens;
        this.loyalty = loyalty;
        this.membership = membership;
        this.orders = orders;
        this.notifications = notifications;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public PageResponse<CustomerListItem> search(String q, UserStatus status, int page, int size) {
        Specification<User> spec = (root, query, cb) -> {
            List<Predicate> ps = new ArrayList<>();
            ps.add(cb.equal(root.get("role"), UserRole.CUSTOMER));
            if (status != null) {
                ps.add(cb.equal(root.get("status"), status));
            }
            if (q != null && !q.isBlank()) {
                String like = "%" + q.trim().toLowerCase() + "%";
                ps.add(cb.or(cb.like(cb.lower(root.get("fullName")), like),
                        cb.like(cb.lower(root.get("phone")), like),
                        cb.like(cb.lower(root.get("email")), like)));
            }
            return cb.and(ps.toArray(new Predicate[0]));
        };
        var result = users.findAll(spec, PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100),
                Sort.by(Sort.Direction.DESC, "createdAt")));
        return PageResponse.of(result, AdminCustomerService::listItem);
    }

    @Transactional(readOnly = true)
    public CustomerDetail detail(UUID id) {
        User u = customer(id);
        return new CustomerDetail(u.getId(), u.getPhone(), u.getFullName(), u.getEmail(), u.getDateOfBirth(),
                u.getGender(), u.getPreferredLanguage(), u.getStatus(), u.getCreatedAt(), u.getLastLoginAt(),
                loyalty.summary(id), membership.list(id), orders.list(id, 0, 10));
    }

    /** Locks or unlocks a customer account. Locking also ends every session immediately. */
    @Transactional
    public CustomerListItem setStatus(UUID actor, UUID id, CustomerStatusRequest req) {
        if (req.status() == UserStatus.DELETED) {
            throw AppException.badRequest("INVALID_STATUS", "Accounts are deleted by the customer, not by admins");
        }
        User u = customer(id);
        if (u.getStatus() == UserStatus.DELETED) {
            throw AppException.conflict("ACCOUNT_DELETED", "This account has been deleted");
        }
        Map<String, Object> before = audit.snapshot(u);
        u.setStatus(req.status());
        u = users.save(u);
        if (req.status() == UserStatus.LOCKED) {
            refreshTokens.revokeAllForUser(id, Instant.now());
        }
        Map<String, Object> after = audit.snapshot(u);
        after.put("reason", req.reason());
        audit.record(actor, req.status() == UserStatus.LOCKED ? "CUSTOMER_LOCK" : "CUSTOMER_UNLOCK", "User", id,
                before, after);
        return listItem(u);
    }

    /** Manual points/bubbles correction. Always carries a reason and always produces an audit record. */
    @Transactional
    public void adjustLoyalty(UUID actor, UUID id, LoyaltyAdjustmentRequest req) {
        if (req.amount() == 0) {
            throw AppException.badRequest("INVALID_AMOUNT", "The adjustment amount cannot be zero");
        }
        User u = customer(id);
        if (u.getStatus() != UserStatus.ACTIVE) {
            throw AppException.conflict("ACCOUNT_NOT_ACTIVE", "Only active accounts can be adjusted");
        }
        int before = loyalty.summaryFor(id, req.balanceType());
        var entry = loyalty.append(id, req.balanceType(), LedgerType.MANUAL_ADJUSTMENT, req.amount(), "ADMIN", null,
                req.reason(), null, actor);
        audit.record(actor, "LOYALTY_ADJUSTMENT", "User", id,
                Map.of("balanceType", req.balanceType(), "balance", before),
                Map.of("balanceType", req.balanceType(), "balance", entry.getBalanceAfter(),
                        "amount", req.amount(), "reason", req.reason()));
        notifications.create(id, NotificationCategory.LOYALTY, "Balance updated",
                "Your " + (req.balanceType().name().equals("POINTS") ? "points" : "Reward Bubbles")
                        + " balance was adjusted by " + req.amount() + ".", "mori://rewards");
    }

    private User customer(UUID id) {
        return users.findById(id).filter(u -> u.getRole() == UserRole.CUSTOMER)
                .orElseThrow(() -> AppException.notFound("CUSTOMER_NOT_FOUND", "Customer not found"));
    }

    private static CustomerListItem listItem(User u) {
        return new CustomerListItem(u.getId(), u.getPhone(), u.getFullName(), u.getEmail(), u.getStatus(),
                u.getCreatedAt());
    }
}
