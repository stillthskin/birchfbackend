package com.birch.site.utills.models;


import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;

import java.util.Set;

@Data
@Builder
@AllArgsConstructor
public class OrgIdExtractionResult {
    private final Long organizationId;
    private final Long userOrganizationId;
    private final Set<String> roles;
    private final boolean privilegedAccess;  // Renamed field
    private final boolean success;
    private final String errorMessage;

    /**
     * Static factory method for failure cases
     */
    public static OrgIdExtractionResult failure(String errorMessage) {
        return OrgIdExtractionResult.builder()
                .success(false)
                .errorMessage(errorMessage)
                .roles(Set.of())
                .privilegedAccess(false)
                .build();
    }

    /**
     * Static factory method for success cases (backward compatibility)
     */
    public static OrgIdExtractionResult success(Long orgId, Long userOrgId, Set<String> roles, boolean privilegedAccess) {
        return OrgIdExtractionResult.builder()
                .organizationId(orgId)
                .userOrganizationId(userOrgId)
                .roles(roles)
                .privilegedAccess(privilegedAccess)
                .success(true)
                .build();
    }
}