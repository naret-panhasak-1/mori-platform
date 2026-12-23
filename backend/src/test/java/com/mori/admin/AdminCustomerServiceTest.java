package com.mori.admin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.mori.admin.AdminDtos.CustomerListItem;
import com.mori.admin.AdminDtos.CustomerStatusRequest;
import com.mori.admin.AdminDtos.LoyaltyAdjustmentRequest;
import com.mori.audit.AuditService;
import com.mori.auth.RefreshTokenRepository;
import com.mori.common.AppException;
import com.mori.loyalty.BalanceType;
import com.mori.loyalty.LoyaltyEntry;
import com.mori.loyalty.LoyaltyService;
import com.mori.membership.MembershipService;
import com.mori.notification.NotificationService;
import com.mori.order.OrderService;
import com.mori.user.User;
import com.mori.user.UserRepository;
import com.mori.user.UserRole;
import com.mori.user.UserStatus;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class AdminCustomerServiceTest {

    private final UserRepository users = mock(UserRepository.class);
    private final RefreshTokenRepository refreshTokens = mock(RefreshTokenRepository.class);
    private final LoyaltyService loyalty = mock(LoyaltyService.class);
    private final NotificationService notifications = mock(NotificationService.class);
    private final AuditService audit = mock(AuditService.class);
    private final AdminCustomerService service = new AdminCustomerService(users, refreshTokens, loyalty,
            mock(MembershipService.class), mock(OrderService.class), notifications, audit);

    private final UUID actor = UUID.randomUUID();
    private User customer;

    @BeforeEach
    void setUp() {
        customer = new User();
        customer.setId(UUID.randomUUID());
        customer.setRole(UserRole.CUSTOMER);
        customer.setStatus(UserStatus.ACTIVE);
        when(users.findById(customer.getId())).thenReturn(Optional.of(customer));
        when(users.save(any())).thenAnswer(i -> i.getArgument(0));
    }

    @Test
    void lockingEndsEverySession() {
        CustomerListItem item = service.setStatus(actor, customer.getId(),
                new CustomerStatusRequest(UserStatus.LOCKED, "suspected fraud"));

        assertEquals(UserStatus.LOCKED, item.status());
        verify(refreshTokens).revokeAllForUser(eq(customer.getId()), any(Instant.class));
        verify(audit).record(eq(actor), eq("CUSTOMER_LOCK"), eq("User"), eq(customer.getId()), any(), any());
    }

    @Test
    void unlockingDoesNotTouchSessions() {
        customer.setStatus(UserStatus.LOCKED);
        service.setStatus(actor, customer.getId(), new CustomerStatusRequest(UserStatus.ACTIVE, "verified by phone"));
        verify(refreshTokens, never()).revokeAllForUser(any(), any());
    }

    @Test
    void adminsCannotMarkAccountsDeleted() {
        AppException ex = assertThrows(AppException.class, () -> service.setStatus(actor, customer.getId(),
                new CustomerStatusRequest(UserStatus.DELETED, "not allowed here")));
        assertEquals("INVALID_STATUS", ex.getCode());
    }

    @Test
    void staffAccountsAreNotCustomers() {
        customer.setRole(UserRole.ADMIN);
        AppException ex = assertThrows(AppException.class, () -> service.setStatus(actor, customer.getId(),
                new CustomerStatusRequest(UserStatus.LOCKED, "wrong endpoint")));
        assertEquals("CUSTOMER_NOT_FOUND", ex.getCode());
    }

    @Test
    void zeroAdjustmentIsRejected() {
        AppException ex = assertThrows(AppException.class, () -> service.adjustLoyalty(actor, customer.getId(),
                new LoyaltyAdjustmentRequest(BalanceType.POINTS, 0, "no change")));
        assertEquals("INVALID_AMOUNT", ex.getCode());
    }

    @Test
    void lockedAccountsCannotBeAdjusted() {
        customer.setStatus(UserStatus.LOCKED);
        AppException ex = assertThrows(AppException.class, () -> service.adjustLoyalty(actor, customer.getId(),
                new LoyaltyAdjustmentRequest(BalanceType.POINTS, 50, "goodwill gesture")));
        assertEquals("ACCOUNT_NOT_ACTIVE", ex.getCode());
    }

    @Test
    void adjustmentIsLedgeredAuditedAndNotified() {
        LoyaltyEntry entry = new LoyaltyEntry();
        entry.setBalanceAfter(150);
        when(loyalty.summaryFor(customer.getId(), BalanceType.POINTS)).thenReturn(100);
        when(loyalty.append(any(), any(), any(), anyInt(), any(), any(), any(), any(), any())).thenReturn(entry);

        service.adjustLoyalty(actor, customer.getId(), new LoyaltyAdjustmentRequest(BalanceType.POINTS, 50,
                "Missing points from order"));

        verify(audit).record(eq(actor), eq("LOYALTY_ADJUSTMENT"), eq("User"), eq(customer.getId()), any(), any());
        verify(notifications).create(eq(customer.getId()), any(), any(), any(), any());
    }
}
