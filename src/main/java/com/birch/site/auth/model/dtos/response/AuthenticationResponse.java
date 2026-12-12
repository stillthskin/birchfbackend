package com.birch.site.auth.model.dtos.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Set;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class AuthenticationResponse {

  private String accessToken;
  private String username;
  private String firstName;
  private String lastName;
  private Set<String> roles;
  private Set<String> permission;
  private long userId;
  private String refreshToken;
  private String userPhoneNumber;
  private boolean success ;
  private  boolean isFistTimeLogin;
  private Long orgId;
  private String displayName;
  private String orgLogoUrl;
  private String message;

}
