package com.mori.admin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.mori.admin.AdminDtos.AdminUserDto;
import com.mori.admin.AdminDtos.CreateStaffRequest;
import com.mori.admin.AdminDtos.UpdateStaffRequest;
import com.mori.audit.AuditService;
import com.mori.auth.RefreshTokenRepository;
import com.mori.common.AppException;
import com.mori.user.User;
import com.mori.user.UserRepository;
import com.mori.user.UserRole;
import com.mori.user.UserStatus;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

class AdminUserServiceTest {

    private final UserRepository users = mock(UserRepository.class);
    private final RefreshTokenRepository refreshTokens = mock(RefreshTokenRepository.class);
    private final PasswordEncoder encoder = mock(PasswordEncoder.class);
    private final AdminUserService service = new AdminUserService(users, refreshTokens, encoder, mock(AuditService.class));

    private final UUID actor = UUID.randomUUID();
    private User staff;

    @BeforeEach
    void setUp() {
        staff = new User();
        staff.setId(UUID.randomUUID());
        staff.setEmail("manager@mori.test");
        staff.setRole(UserRole.OUTLET_MANAGER);
        staff.setStatus(UserStatus.ACTIVE);
        when(users.findById(staff.getId())).thenReturn(Optional.of(staff));
        when(users.save(any())).thenAnswer(i -> i.getArgument(0));
        when(encoder.encode(any())).thenReturn("encoded");
    }

    private void assertCode(String code, Runnable action) {
        assertEquals(code, assertThrows(AppException.class, action::run).getCode());
    }

    @Test
    void createRejectsTheCustomerRole() {
        assertCode("INVALID_ROLE", () -> service.create(actor,
                new CreateStaffRequest("a@mori.test", "long-password-1", "A", UserRole.CUSTOMER)));
    }

    @Test
    void createRejectsWeakPasswords() {
        assertCode("WEAK_PASSWORD", () -> service.create(actor,
                new CreateStaffRequest("a@mori.test", "onlyletterspassword", "A", UserRole.ADMIN)));
    }

    @Test
    void createRejectsDuplicateEmail() {
        when(users.existsByEmailIgnoreCase("a@mori.test")).thenReturn(true);
        assertCode("EMAIL_IN_USE", () -> service.create(actor,
                new CreateStaffRequest("A@mori.test", "long-password-1", "A", UserRole.ADMIN)));
    }

    @Test
    void createStoresAnEncodedPasswordAndLowercaseEmail() {
        AdminUserDto dto = service.create(actor,
                new CreateStaffRequest(" New@Mori.Test ", "long-password-1", " New Admin ", UserRole.ADMIN));

        assertEquals("new@mori.test", dto.email());
        assertEquals("New Admin", dto.fullName());
        verify(encoder).encode("long-password-1");
    }

    @Test
    void cannotChangeYourOwnRole() {
        assertCode("CANNOT_CHANGE_OWN_ROLE", () -> service.update(staff.getId(), staff.getId(),
                new UpdateStaffRequest(null, UserRole.ADMIN)));
    }

    @Test
    void cannotLockYourOwnAccount() {
        assertCode("CANNOT_CHANGE_OWN_STATUS", () -> service.setStatus(staff.getId(), staff.getId(), UserStatus.LOCKED));
    }

    @Test
    void lockingEndsTheirSessions() {
        service.setStatus(actor, staff.getId(), UserStatus.LOCKED);
        verify(refreshTokens).revokeAllForUser(eq(staff.getId()), any(Instant.class));
    }

    @Test
    void passwordResetEncodesAndEndsSessions() {
        service.resetPassword(actor, staff.getId(), "another-long-pass-2");
        verify(encoder).encode("another-long-pass-2");
        verify(refreshTokens).revokeAllForUser(eq(staff.getId()), any(Instant.class));
    }

    @Test
    void customersAreNotManagedHere() {
        staff.setRole(UserRole.CUSTOMER);
        assertCode("USER_NOT_FOUND", () -> service.setStatus(actor, staff.getId(), UserStatus.LOCKED));
    }
}
