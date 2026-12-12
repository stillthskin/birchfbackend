package com.birch.site.utills.models;


import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class WelcomeEmailTemplateDto {

    private Long userId;
    private String email;
    private String firstName;
    private String password;
    private String channel;

}
