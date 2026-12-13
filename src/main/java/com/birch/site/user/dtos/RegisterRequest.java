package com.birch.site.user.dtos;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Self-registration payload (/auth/register). Has no role: registered users are always USER.
 * No password is accepted: a temporary one is generated and emailed to the user.
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class RegisterRequest {
    private String firstname;
    private String lastname;
    private String email;
    private String phoneNumber;
    /** Optional; defaults to the email address (login uses email). */
    private String username;
}
