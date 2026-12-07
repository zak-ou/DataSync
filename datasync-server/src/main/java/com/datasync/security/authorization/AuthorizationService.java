package com.datasync.security.authorization;

import com.datasync.organization.OrganizationRole;
import com.datasync.organization.OrganizationStatus;
import com.datasync.security.service.CurrentUserService;
import com.datasync.security.tenant.TenantContext;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import static com.datasync.security.tenant.TenantContext.PrincipalType.PLATFORM_USER;

@lombok.extern.slf4j.Slf4j
@Service
@RequiredArgsConstructor
public class AuthorizationService {
    private final JdbcClient jdbc;
    private final CurrentUserService users;

    public TenantContext requireOrganizationPermission(UUID organization, Permission permission) {
        return membership(organization, null, permission);
    }

    public TenantContext requireProjectPermission(UUID organization, UUID project, Permission permission) {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.isAuthenticated()
                && authentication.getPrincipal() instanceof TenantContext context) {
            if (!organization.equals(context.organizationId()) || !project.equals(context.projectId())) {
                throw denied(HttpStatus.NOT_FOUND, "PROJECT_NOT_FOUND");
            }
            return requirePermission(context, permission);
        }
        return membership(organization, project, permission);
    }

    public void requireDevice(TenantContext context, UUID deviceId) {
        if (context.deviceId() != null && !context.deviceId().equals(deviceId)) {
            throw denied(HttpStatus.FORBIDDEN, "DEVICE_IDENTITY_MISMATCH");
        }
    }

    private TenantContext membership(UUID organization, UUID project, Permission permission) {
        UUID user = users.requireCurrentUser().getId();
        var membership = jdbc.sql("""
                select o.status, m.role from organization_members m join organizations o on o.id = m.organization_id
                where m.organization_id = :organization and m.user_id = :user
                """).param("organization", organization).param("user", user)
                .query((row, index) -> new Membership(OrganizationStatus.valueOf(row.getString("status")),
                        OrganizationRole.valueOf(row.getString("role")))).optional()
                .orElseThrow(() -> denied(HttpStatus.NOT_FOUND, project == null
                        ? "ORGANIZATION_NOT_FOUND" : "PROJECT_NOT_FOUND"));
        if (membership.status() != OrganizationStatus.ACTIVE) {
            throw denied(HttpStatus.FORBIDDEN, "ORGANIZATION_SUSPENDED");
        }
        return requirePermission(new TenantContext(organization, project, null, user, PLATFORM_USER,
                membership.role(), RolePermissionMapping.permissions(membership.role())), permission);
    }

    private TenantContext requirePermission(TenantContext context, Permission permission) {
        if (!context.permissions().contains(permission)) {
            throw denied(HttpStatus.FORBIDDEN, "INSUFFICIENT_PERMISSION");
        }
        return context;
    }

    public static ResponseStatusException denied(HttpStatus status, String code) {
        if (status == HttpStatus.FORBIDDEN || status == HttpStatus.NOT_FOUND || status == HttpStatus.UNAUTHORIZED) {
            log.warn("Authorization denied status={} reason={}", status.value(), code);
        }
        var error = new ResponseStatusException(status, code);
        error.getBody().setProperty("errorCode", code);
        return error;
    }

    private record Membership(OrganizationStatus status, OrganizationRole role) {}
}
