package com.birch.site.user.dtos;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Admin "add user" payload (/users). Self-registration uses {@link RegisterRequest}, which has no role.
 * No password is accepted: a temporary one is generated and emailed to the user.
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class CreateUserRequest {
    private String firstname;
    private String lastname;
    private String email;
    private String phoneNumber;
    /** Optional; defaults to the email address (login uses email). */
    private String username;
    /** Optional; defaults to USER. One of USER, APPROVER_1, APPROVER_2, ADMIN, SUPER_ADMIN. */
    private String role;
}
