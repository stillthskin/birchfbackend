package com.birch.site.user.dtos;

import com.birch.site.user.Role;
import com.birch.site.user.User;
import com.birch.site.user.UserStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class UserResponse {
    private Long userId;
    private String firstname;
    private String lastname;
    private String username;
    private String email;
    private String phoneNumber;
    private Role role;
    private UserStatus status;
    private boolean firstTimeLogin;
    private LocalDateTime createdDate;

    public static UserResponse from(User user) {
        return UserResponse.builder()
                .userId(user.getUsrId())
                .firstname(user.getFirstname())
                .lastname(user.getLastname())
                .username(user.getUsername())
                .email(user.getEmail())
                .phoneNumber(user.getPhoneNumber())
                .role(user.getRole())
                .status(user.getUsrStatus())
                .firstTimeLogin(user.isFirstTimeLogin())
                .createdDate(user.getCreatedDate())
                .build();
    }
}
