package com.birch.site.auth.service;


import com.birch.site.auth.model.dtos.request.AuthenticationRequest;
import com.birch.site.auth.model.dtos.response.AuthenticationResponse;
import com.birch.site.auth.model.entity.Token;
import com.birch.site.auth.model.enums.TokenType;
import com.birch.site.auth.repository.TokenRepository;
import com.birch.site.config.security.JwtService;
import com.birch.site.user.User;
import com.birch.site.user.UserRepository;
import com.birch.site.user.UserService;
import com.birch.site.user.UserStatus;
import com.birch.site.utills.models.OrgIdExtractionResult;
import com.birch.site.utills.services.OrganizationSecurityUtilService;
import com.birch.site.utills.services.UtilsService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;


@Service
@RequiredArgsConstructor
@Slf4j
public class AuthenticationService {
    private final UserRepository userManagementService;
    private final TokenRepository tokenRepository;
    private final UtilsService utilsService;
    private final JwtService jwtService;
    private final AuthenticationManager authenticationManager;
    private final PasswordEncoder passwordEncoder;



    public AuthenticationResponse authenticate(AuthenticationRequest request) {
        try {
            authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(request.getUsername(), request.getPassword())
            );

            User user = userManagementService.findByEmail(request.getUsername())
                    .orElseThrow(() -> new RuntimeException("User not found"));

            // Check if user account is locked
            if (user.getNoOfRetries() >= 4) {
                user.setUsrStatus(UserStatus.LOCKED);
                userManagementService.save(user);
                return AuthenticationResponse.builder()
                        .accessToken(null)
                        .success(false)
                        .message("USER ACCOUNT BLOCKED DUE TO TOO MANY FAILED ATTEMPTS")
                        .build();
            }


            // Check user status
            if (!UserStatus.ACTIVE.equals(user.getUsrStatus())) {
                return AuthenticationResponse.builder()
                        .accessToken(null)
                        .success(false)
                        .message("USER ACCOUNT IS " + user.getUsrStatus())
                        .build();
            }

            // Reset retry counter on successful login
            if (user.getNoOfRetries() > 0) {
                user.setNoOfRetries(0);
                userManagementService.save(user);
            }


//            boolean otpRequired = Boolean.parseBoolean(utilsService.getSysParameter("OTP_REQUIRED").getJspValue());

//            if (otpRequired) {
//                if (request.getOtp() == null || !otpService.validateOtp(user, request.getOtp())) {
//                    return AuthenticationResponse.builder()
//                            .accessToken("INVALID OR EXPIRED OTP")
//                            .success(false)
//                            .build();
//                }
//            }

            // Revoke all existing tokens
            revokeAllUserTokens(user.getUsrId());

            // Generate new tokens
            String jwtToken = jwtService.generateToken(user);
            String refreshToken = jwtService.generateRefreshToken(user);

            // save the new token
            saveUserToken(user.getUsrId(), jwtToken);

//
            // Extract roles and permissions
//            Set<String> roles = user.getProfiles().stream()
//                    .map(AppProfile::getName)
//                    .collect(Collectors.toSet());
//
//            Set<String> permissions = user.getAllPermissions().stream()
//                    .map(AppPermission::getName)
//                    .collect(Collectors.toSet());
////
            return AuthenticationResponse.builder()
                    .accessToken(jwtToken)
                    .refreshToken(refreshToken)
                    .userId(user.getUsrId())
                    .username(user.getUsername())
                    .isFistTimeLogin(user.isFirstTimeLogin())
                    .firstName(user.getFirstname())
                    .lastName(user.getLastname())
                    .roles(user.getRole() == null ? java.util.Set.of() : java.util.Set.of(user.getRole().name()))
                    .userPhoneNumber(user.getPhoneNumber())
                    .message("Authentication Successful")
                    .success(true)
                    .build();

        } catch (BadCredentialsException e) {
           // handle invalid credentials
            return handleFailedLogin(request.getUsername());
        }  catch (Exception e) {
            log.error("Authentication error for user {}: {}", request.getUsername(), e.getMessage());
            return AuthenticationResponse.builder()
                    .accessToken(null)
                    .success(false)
                    .message("Authentication failed: " + e.getMessage())
                    .build();
        }
    }

    private AuthenticationResponse handleFailedLogin(String username) {
        try {
            User user = userManagementService.findByEmail(username).orElseThrow(() -> new RuntimeException("user with this email not found"));
            int retries = user.getNoOfRetries() + 1;
            user.setNoOfRetries(retries);

            if (retries >= 4) {
                user.setUsrStatus(UserStatus.LOCKED);
            }

            userManagementService.save(user);

            int remainingAttempts = 4 - retries;
            String message = remainingAttempts > 0 ?
                    "INVALID CREDENTIALS. " + remainingAttempts + " ATTEMPTS REMAINING" :
                    "ACCOUNT LOCKED DUE TO TOO MANY FAILED ATTEMPTS";

            return AuthenticationResponse.builder()
                    .accessToken(null)
                    .success(false)
                    .message(message)
                    .build();

        } catch (Exception e) {
            log.error("Error handling failed login for user {}: {}", username, e.getMessage());
            return AuthenticationResponse.builder()
                    .accessToken(null)
                    .success(false)
                    .message("INVALID CREDENTIALS")
                    .build();
        }
    }

    private void saveUserToken(Long userId, String jwtToken) {
        var token = Token.builder().usrId(userId).token(jwtToken).tokenType(TokenType.BEARER).expired(false).revoked(false).build();
        tokenRepository.save(token);
    }

    public boolean revokeAllUserTokens(Long userId) {
        var validUserTokens = tokenRepository.findAllValidTokenByUser(userId);
        if (validUserTokens.isEmpty()) return false;

        validUserTokens.forEach(token -> {
            token.setExpired(true);
            token.setRevoked(true);
        });
        tokenRepository.saveAll(validUserTokens);
        return true;
    }

    public AuthenticationResponse refreshToken(HttpServletRequest request) {
        final String authHeader = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            throw new IllegalArgumentException("Missing or invalid Authorization header");
        }

        String refreshToken = authHeader.substring(7);
        String userEmail = jwtService.extractUsername(refreshToken);

        if (userEmail == null) {
            throw new IllegalArgumentException("Invalid refresh token");
        }

        User user = userManagementService.findByEmail(userEmail)
                .orElseThrow(() -> new RuntimeException("User not found"));

        if (!jwtService.isTokenValid(refreshToken, user)) {
            throw new IllegalArgumentException("Invalid refresh token");
        }

        var accessToken = jwtService.generateToken(user);
        revokeAllUserTokens(user.getUsrId());
        saveUserToken(user.getUsrId(), accessToken);

        return AuthenticationResponse.builder()
                .accessToken(accessToken)
                .refreshToken(refreshToken)
                .success(true)
                .message("Token refreshed successfully")
                .build();
    }

    @Transactional
    public Boolean resetFirstTimePassword(HttpServletRequest request, String newPassword) {
        try {
            String token = OrganizationSecurityUtilService.extractedAccessTokenFromRequestHeader(request);
            String userEmail = jwtService.extractUsername(token);

            log.info("Resetting first time password for user: {}", userEmail);

            User user = userManagementService.findByEmail(userEmail).orElseThrow(() -> new RuntimeException("User Not found"));

            if (jwtService.isTokenValid(token, user)) {
                user.setPassword(passwordEncoder.encode(newPassword));
                user.setFirstTimeLogin(false);
                userManagementService.save(user);

                // Revoke existing tokens after password change
                revokeAllUserTokens(user.getUsrId());

                log.info("First time password reset successful for user: {}", userEmail);
                return true;
            } else {
                log.warn("Invalid token for password reset: {}", userEmail);
                return false;
            }
        } catch (Exception e) {
            log.error("Error resetting first time password: {}", e.getMessage());
            return false;
        }
    }

    @Transactional
    public Boolean normalPasswordReset(String email, String newPassword) {
        try {
            User user = userManagementService.findByEmail(email)
                    .orElseThrow(() -> new RuntimeException("User not found"));
            user.setPassword(passwordEncoder.encode(newPassword));
            user.setFirstTimeLogin(false);
            var userData = userManagementService.save(user);

            // Revoke existing tokens after password change
            revokeAllUserTokens(user.getUsrId());

            log.info("Normal password reset successful for user: {}", email);
            return userData != null;
        } catch (Exception e) {
            log.error("Error in normal password reset for user {}: {}", email, e.getMessage());
            return false;
        }
    }



    public Long extractUserId(String token) {
        return jwtService.extractClaim(token, claims -> claims.get("userId", Long.class));
    }


    public Long extractOrganizationId(String token) {
        return jwtService.extractClaim(token, claims -> claims.get("organizationId", Long.class));
    }

    /**
     * Extracting roles from JWT token with better type handling
     */
    public Set<String> extractRolesFromToken(String token) {
        return jwtService.extractClaim(token, claims -> {
            Object rolesObj = claims.get("profiles");
            return extractStringSetFromClaim(rolesObj, "profiles");
        });
    }

    /**
     * Extracting permissions from JWT token
     */
    public Set<String> extractPermissionsFromToken(String token) {
        return jwtService.extractClaim(token, claims -> {
            Object permissionsObj = claims.get("permissions");
            return extractStringSetFromClaim(permissionsObj, "permissions");
        });
    }

    private Set<String> extractStringSetFromClaim(Object claimObj, String claimName) {
        if (claimObj == null) {
            return Set.of();
        }

        try {
            if (claimObj instanceof List) {
                @SuppressWarnings("unchecked")
                List<Object> list = (List<Object>) claimObj;
                return list.stream()
                        .map(Object::toString)
                        .collect(Collectors.toSet());
            } else if (claimObj instanceof Set) {
                @SuppressWarnings("unchecked")
                Set<Object> set = (Set<Object>) claimObj;
                return set.stream()
                        .map(Object::toString)
                        .collect(Collectors.toSet());
            } else {
                log.warn("Unexpected type for claim {}: {}", claimName, claimObj.getClass().getName());
                return Set.of();
            }
        } catch (Exception e) {
            log.error("Error extracting {} from token: {}", claimName, e.getMessage());
            return Set.of();
        }
    }

    /**
     * checks if the user has any privileged roles
     */
    public boolean hasPrivilegedRole(Set<String> roles) {
        var privilegedRoles = Set.of("SUPER_ADMIN", "SUPPORT_USER", "PRODUCT_OWNER");

        log.warn("extracted roles===============> {}", new HashSet<>(roles));

        return roles.stream()
                .anyMatch(role -> privilegedRoles.contains(role.toUpperCase()));
    }


    // Alternative method if you want to extract from HttpServletRequest path directly
    /**
     * Extracts organization ID from request path for privileged roles
     * This method parses the URL path to find organization ID
     */

    public OrgIdExtractionResult extractOrganizationIdWithPrivileges(HttpServletRequest request, String orgIdQueryParamName) {
        try {
            final String authHeader = request.getHeader(HttpHeaders.AUTHORIZATION);
            if (authHeader == null || !authHeader.startsWith("Bearer ")) {
                return OrgIdExtractionResult.failure("Missing or invalid Authorization header");
            }
            var token = authHeader.substring(7).trim();
            var roles = extractRolesFromToken(token);

            // Extract user's own organization ID from token
            var userOrgId = extractOrganizationId(token);

            if (hasPrivilegedRole(roles)) {
                var paramName = orgIdQueryParamName != null ? orgIdQueryParamName : "orgId";
                var orgIdValue = request.getParameter(paramName);

                if (orgIdValue != null && !orgIdValue.trim().isEmpty()) {
                    try {
                        var requestedOrgId = Long.parseLong(orgIdValue.trim());
                        return OrgIdExtractionResult.builder()
                                .organizationId(requestedOrgId)
                                .userOrganizationId(userOrgId)
                                .roles(roles)
                                .privilegedAccess(true)
                                .success(true)
                                .build();
                    } catch (NumberFormatException e) {
                        return OrgIdExtractionResult.failure("Invalid orgId format: " + orgIdValue);
                    }
                } else {
                    // No orgId provided in query param, use user's own orgId
                    return OrgIdExtractionResult.builder()
                            .organizationId(userOrgId)
                            .userOrganizationId(userOrgId)
                            .roles(roles)
                            .privilegedAccess(true)
                            .success(true)
                            .build();
                }
            } else {
                // User doesn't have privileged roles - only return their own orgId
                return OrgIdExtractionResult.builder()
                        .organizationId(userOrgId)
                        .userOrganizationId(userOrgId)
                        .roles(roles)
                        .privilegedAccess(false)
                        .success(true)
                        .build();
            }
        } catch (Exception e) {
            return OrgIdExtractionResult.failure("Error extracting orgId: " + e.getMessage());
        }
    }


}



