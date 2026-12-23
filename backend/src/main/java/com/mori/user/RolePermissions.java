package com.mori.user;

import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/** Resolves the permissions of a back-office user: role defaults, or the explicit list saved for the user. */
public final class RolePermissions {

    private RolePermissions() {
    }

    public static Set<AdminPermission> defaultsFor(UserRole role) {
        return switch (role) {
            case SUPER_ADMIN -> EnumSet.allOf(AdminPermission.class);
            case ADMIN -> {
                Set<AdminPermission> all = EnumSet.allOf(AdminPermission.class);
                all.remove(AdminPermission.MANAGE_ADMINS);
                yield all;
            }
            case OUTLET_MANAGER, OUTLET_STAFF -> EnumSet.of(AdminPermission.VIEW_ORDERS, AdminPermission.UPDATE_ORDER);
            case CUSTOMER -> Collections.emptySet();
        };
    }

    /** @param stored comma-separated names saved on the user, or null/blank to use the role defaults */
    public static Set<AdminPermission> resolve(UserRole role, String stored) {
        if (role == UserRole.SUPER_ADMIN || role == UserRole.CUSTOMER || stored == null || stored.isBlank()) {
            return defaultsFor(role);
        }
        Set<AdminPermission> result = EnumSet.noneOf(AdminPermission.class);
        for (String name : stored.split(",")) {
            try {
                result.add(AdminPermission.valueOf(name.trim()));
            } catch (IllegalArgumentException ignored) {
                // An unknown name (for example from an older version) grants nothing.
            }
        }
        return result;
    }

    /** Validates and serialises a requested list; null or empty means "role defaults" (stored as null). */
    public static String serialize(List<String> requested) {
        if (requested == null || requested.isEmpty()) {
            return null;
        }
        Set<AdminPermission> parsed = requested.stream()
                .map(name -> AdminPermission.valueOf(name.trim()))
                .collect(Collectors.toCollection(() -> EnumSet.noneOf(AdminPermission.class)));
        return parsed.stream().map(Enum::name).sorted().collect(Collectors.joining(","));
    }

    public static List<String> names(Set<AdminPermission> permissions) {
        return permissions.stream().map(Enum::name).sorted().toList();
    }

    public static boolean isValid(List<String> requested) {
        if (requested == null) {
            return true;
        }
        return requested.stream().allMatch(n -> n != null
                && Arrays.stream(AdminPermission.values()).anyMatch(p -> p.name().equals(n.trim())));
    }
}
