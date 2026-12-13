package com.birch.site.user.dtos;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Update user (/users/{userId}). Every field is optional: only the fields sent are changed.
 * Email is not editable here because it is the login identity.
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class UpdateUserRequest {
    private String firstname;
    private String lastname;
    private String phoneNumber;
    private String username;
    /** One of USER, APPROVER_1, APPROVER_2, ADMIN, SUPER_ADMIN. */
    private String role;
}
