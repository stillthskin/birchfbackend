package com.birch.site.user;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * One role per user. Permissions will be layered on top of these later.
 * Spring Security sees each role as the authority "ROLE_" + name().
 */
public enum Role {
    USER,
    APPROVER_1,
    APPROVER_2,
    ADMIN,
    SUPER_ADMIN;

    /** Which roles a user with this role may give to a user they add. */
    public Set<Role> assignableRoles() {
        return switch (this) {
            case SUPER_ADMIN -> EnumSet.allOf(Role.class);
            case ADMIN -> EnumSet.of(USER, APPROVER_1, APPROVER_2);
            default -> EnumSet.noneOf(Role.class);
        };
    }

    public boolean canAssign(Role role) {
        return assignableRoles().contains(role);
    }

    /** Parses a role name, case-insensitive; blank means USER. */
    public static Role parse(String value) {
        if (value == null || value.isBlank()) {
            return USER;
        }
        try {
            return Role.valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Role must be one of: " + Arrays.stream(values())
                    .map(Enum::name).collect(Collectors.joining(", ")));
        }
    }
}
