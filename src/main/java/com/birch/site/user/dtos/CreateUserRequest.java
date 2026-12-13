package com.birch.site.user.dtos;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Payload shared by self-registration (/auth/register) and admin "add user" (/users).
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
}
