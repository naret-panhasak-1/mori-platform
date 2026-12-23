package com.mori.user;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class RolePermissionsTest {

    @Test
    void superAdminHasEverythingAndIgnoresStoredOverrides() {
        Set<AdminPermission> all = RolePermissions.resolve(UserRole.SUPER_ADMIN, "VIEW_ORDERS");
        assertEquals(AdminPermission.values().length, all.size());
    }

    @Test
    void adminDefaultsIncludeEverythingExceptManagingAdmins() {
        Set<AdminPermission> admin = RolePermissions.resolve(UserRole.ADMIN, null);
        assertTrue(admin.contains(AdminPermission.MANAGE_PRODUCTS));
        assertFalse(admin.contains(AdminPermission.MANAGE_ADMINS));
    }

    @Test
    void outletStaffOnlyHandleOrdersByDefault() {
        assertEquals(Set.of(AdminPermission.VIEW_ORDERS, AdminPermission.UPDATE_ORDER),
                RolePermissions.resolve(UserRole.OUTLET_STAFF, ""));
    }

    @Test
    void storedListOverridesTheRoleDefaultsForAdmin() {
        Set<AdminPermission> custom = RolePermissions.resolve(UserRole.ADMIN, "VIEW_ORDERS, VIEW_REPORTS");
        assertEquals(Set.of(AdminPermission.VIEW_ORDERS, AdminPermission.VIEW_REPORTS), custom);
    }

    @Test
    void unknownStoredNamesGrantNothing() {
        assertTrue(RolePermissions.resolve(UserRole.ADMIN, "NOT_A_PERMISSION").isEmpty());
    }

    @Test
    void serializeSortsAndValidates() {
        assertEquals("MANAGE_OUTLETS,VIEW_ORDERS", RolePermissions.serialize(List.of("VIEW_ORDERS", "MANAGE_OUTLETS")));
        assertNull(RolePermissions.serialize(List.of()));
        assertNull(RolePermissions.serialize(null));
        assertThrows(IllegalArgumentException.class, () -> RolePermissions.serialize(List.of("BOGUS")));
    }

    @Test
    void isValidRejectsUnknownNames() {
        assertTrue(RolePermissions.isValid(List.of("VIEW_ORDERS")));
        assertFalse(RolePermissions.isValid(List.of("VIEW_ORDERS", "BOGUS")));
        assertTrue(RolePermissions.isValid(null));
    }
}
