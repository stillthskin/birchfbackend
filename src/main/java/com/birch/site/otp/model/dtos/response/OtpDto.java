package com.birch.site.otp.model.dtos.response;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class OtpDto {
    private Long userId;
    private String email;
    private String phone;
    private String firstName;
    private String otp;
    private String channel;
}
