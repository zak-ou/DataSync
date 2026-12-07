package com.datasync.security.authorization;

import com.datasync.organization.OrganizationRole;
import java.util.EnumSet;
import java.util.Set;

import static com.datasync.security.authorization.Permission.*;

public final class RolePermissionMapping {
    private static final Set<Permission> VIEWER = Set.of(ORGANIZATION_READ, MEMBER_READ,
            PROJECT_READ, DEVICE_READ, COLLECTION_READ, DOCUMENT_READ, CONFLICT_READ);
    private static final Set<Permission> DEVELOPER = extend(VIEWER, DEVICE_MANAGE, DEVICE_PROVISION,
            COLLECTION_MANAGE, SYNC_PUSH, SYNC_PULL, CONFLICT_RESOLVE);
    private static final Set<Permission> ADMIN = extend(DEVELOPER, ORGANIZATION_UPDATE, MEMBER_INVITE,
            MEMBER_UPDATE, MEMBER_REMOVE, PROJECT_CREATE, PROJECT_UPDATE, CONFLICT_CONFIGURE,
            API_KEY_READ, API_KEY_MANAGE, AUDIT_READ);
    private static final Set<Permission> OWNER = extend(ADMIN, ORGANIZATION_TRANSFER_OWNERSHIP);

    private RolePermissionMapping() {}

    public static Set<Permission> permissions(OrganizationRole role) {
        return switch (role) {
            case OWNER -> OWNER;
            case ADMIN -> ADMIN;
            case DEVELOPER -> DEVELOPER;
            case VIEWER -> VIEWER;
        };
    }

    private static Set<Permission> extend(Set<Permission> inherited, Permission... additions) {
        EnumSet<Permission> result = EnumSet.copyOf(inherited);
        result.addAll(Set.of(additions));
        return Set.copyOf(result);
    }
}
