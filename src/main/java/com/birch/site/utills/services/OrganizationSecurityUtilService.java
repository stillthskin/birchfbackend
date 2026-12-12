package com.birch.site.utills.services;


import com.birch.site.auth.service.AuthenticationService;
import com.birch.site.config.security.JwtService;
import com.birch.site.utills.models.OrgIdExtractionResult;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.io.IOException;

@Component
@RequiredArgsConstructor
@Slf4j
public class OrganizationSecurityUtilService {

    private final AuthenticationService authenticationService;
    private final JwtService jwtService;

    public OrgIdExtractionResult extractAndValidateOrgIdForRoleCreation(HttpServletRequest request, Long orgId, String operation) {
        try {

            var token = extractedAccessTokenFromRequestHeader(request);
            var roles = authenticationService.extractRolesFromToken(token);
            var userOrgId = authenticationService.extractOrganizationId(token);

            boolean isPrivilegedUser = authenticationService.hasPrivilegedRole(roles);

            // Privileged user logic
            if (isPrivilegedUser) {
                if (orgId != null) {
                    // Privileged user specifying an orgId - create org-specific role
                    return OrgIdExtractionResult.builder()
                            .organizationId(orgId)
                            .userOrganizationId(userOrgId)
                            .roles(roles)
                            .privilegedAccess(true)
                            .success(true)
                            .build();
                } else {
                    // Privileged user not specifying orgId - create system role (null orgId)
                    return OrgIdExtractionResult.builder()
                            .organizationId(null) // This will create a system role
                            .userOrganizationId(userOrgId)
                            .roles(roles)
                            .privilegedAccess(true)
                            .success(true)
                            .build();
                }
            } else {
                // Non-privileged user - can only create roles for their own organization
                if (orgId != null && !orgId.equals(userOrgId)) {
                    return OrgIdExtractionResult.failure("You can only create roles for your own organization");
                }
                return OrgIdExtractionResult.builder()
                        .organizationId(userOrgId) // Use their own orgId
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


    /**
     * Extracts and validates organization ID for the current request
     * Only privileged users (SUPER_ADMIN, SUPPORT_USER, PRODUCT_OWNER) can specify orgId
     * Regular users always use their own organization ID
     */
    public Long extractAndValidateOrgId(HttpServletRequest request, Long requestedOrgId, String operationName) {
        log.info("{} - Requested orgId: {}", operationName, requestedOrgId);

        // Extract organization information from token
        OrgIdExtractionResult extractionResult = authenticationService.extractOrganizationIdWithPrivileges(request, "orgId");

        if (!extractionResult.isSuccess()) {
            log.warn("Access denied for {}: {}", operationName, extractionResult.getErrorMessage());
            throw new AccessDeniedException("Access denied: " + extractionResult.getErrorMessage());
        }

        // Determine target organization ID based on privileges
        Long targetOrgId = determineTargetOrgId(extractionResult, requestedOrgId, operationName);

        log.info("{} - Using target orgId: {} (privileged access: {})",
                operationName, targetOrgId, extractionResult.isPrivilegedAccess());

        return targetOrgId;
    }

    /**
     * Determines the target organization ID based on user privileges
     * Only privileged users can specify orgId parameter
     */
    private Long determineTargetOrgId(OrgIdExtractionResult extractionResult, Long requestedOrgId, String operationName) {
        Long userOrgId = extractionResult.getOrganizationId();

        if (extractionResult.isPrivilegedAccess()) {
            // Privileged users can use provided orgId or their own
            if (requestedOrgId != null) {
                log.info("Privileged user accessing organization: {} (user's org: {})", requestedOrgId, userOrgId);
                return requestedOrgId;
            } else {
                log.info("Privileged user accessing their own organization: {}", userOrgId);
                return userOrgId;
            }
        } else {
            // Non-privileged users CANNOT specify orgId - they always use their own
            if (requestedOrgId != null) {
                log.warn("Non-privileged user attempted to specify orgId: {} (user's org: {})",
                        requestedOrgId, userOrgId);
                throw new AccessDeniedException("Access denied: Cannot specify organization ID. You can only access your own organization.");
            }

            log.info("Non-privileged user accessing their own organization: {}", userOrgId);
            return userOrgId;
        }
    }

    /**
     * Validates if user can access the specified organization
     * Throws AccessDeniedException if not allowed
     */
    public void validateOrgAccess(HttpServletRequest request, Long orgIdToAccess, String operationName) {
        Long userOrgId = extractUserOrgId(request);
        OrgIdExtractionResult extractionResult = getFullExtractionResult(request);

        // Privileged users can access any organization
        if (extractionResult.isPrivilegedAccess()) {
            log.info("Privileged user allowed to access organization: {}", orgIdToAccess);
            return;
        }

        // Non-privileged users can only access their own organization
        if (!userOrgId.equals(orgIdToAccess)) {
            log.warn("Access denied for {}: User from org {} attempted to access org {}",
                    operationName, userOrgId, orgIdToAccess);
            throw new AccessDeniedException("Access denied: Cannot access other organizations");
        }
    }

    /**
     * Overloaded method without operation name
     */
    public Long extractAndValidateOrgId(HttpServletRequest request, Long requestedOrgId) {
        return extractAndValidateOrgId(request, requestedOrgId, "operation");
    }

    /**
     * Extracts organization ID without validation (just gets user's org ID)
     */
    public Long extractUserOrgId(HttpServletRequest request) {
        OrgIdExtractionResult extractionResult = authenticationService.extractOrganizationIdWithPrivileges(request, "orgId");

        if (!extractionResult.isSuccess()) {
            throw new AccessDeniedException("Access denied: " + extractionResult.getErrorMessage());
        }

        return extractionResult.getOrganizationId();
    }

    /**
     * Checks if user has privileged access
     */
    public boolean hasPrivilegedAccess(HttpServletRequest request) {
        OrgIdExtractionResult extractionResult = authenticationService.extractOrganizationIdWithPrivileges(request, "orgId");
        return extractionResult.isSuccess() && extractionResult.isPrivilegedAccess();
    }

    /**
     * Gets full extraction result for advanced use cases
     */
    public OrgIdExtractionResult getFullExtractionResult(HttpServletRequest request) {
        return authenticationService.extractOrganizationIdWithPrivileges(request, "orgId");
    }

    /**
     * Extract user Id
     */
    public Long extractUserIdFromAccessToken(HttpServletRequest request) throws IOException {

        return authenticationService.extractUserId(extractedAccessTokenFromRequestHeader(request));

    }

    public static String extractedAccessTokenFromRequestHeader(HttpServletRequest request) throws IOException {
        final String authHeader = request.getHeader(HttpHeaders.AUTHORIZATION);

        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            throw new IOException("Invalid Authorization Header");
        }

        return authHeader.substring(7).trim();
    }

    public Long extractUserOrgIds(HttpServletRequest request) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();

        if (auth == null || !auth.isAuthenticated()) {
            throw new RuntimeException("Unauthorized: no authentication found");
        }

        boolean isSuperAdmin = auth.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch(role ->
                        role.equalsIgnoreCase("ROLE_SUPER_ADMIN") ||
                                role.equalsIgnoreCase("ROLE_SUPPORT_USER") ||
                                role.equalsIgnoreCase("ROLE_PRODUCT_OWNER") ||
                                role.equalsIgnoreCase("SUPER_ADMIN") ||
                                role.equalsIgnoreCase("SUPPORT_USER") ||
                                role.equalsIgnoreCase("PRODUCT_OWNER")
                );

        String orgIdParam = request.getParameter("orgId");

        if (isSuperAdmin) {
            if (orgIdParam == null || orgIdParam.isBlank()) {
                throw new RuntimeException("Missing 'orgId' parameter for admin user");
            }
            try {
                return Long.parseLong(orgIdParam);
            } catch (NumberFormatException e) {
                throw new RuntimeException("Invalid 'orgId' parameter: must be a number");
            }
        }

        // Non-admin trying to pass orgId manually — deny it
        if (orgIdParam != null) {
            throw new RuntimeException("Access denied: only admin-level users can specify orgId");
        }

        // For non-admin users: extract orgId from token
        return this.extractUserOrgId(request);
    }




}
