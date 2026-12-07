package com.datasync.security.tenant;

import com.datasync.organization.OrganizationRole;
import com.datasync.security.authorization.Permission;
import java.util.Set;
import java.util.UUID;

public record TenantContext(UUID organizationId, UUID projectId, UUID deviceId, UUID principalId,
        PrincipalType principalType, OrganizationRole role, Set<Permission> permissions) {
    public TenantContext {
        permissions = Set.copyOf(permissions);
    }

    public enum PrincipalType {
        PLATFORM_USER, SERVICE_ACCOUNT, DEVICE
    }
}
