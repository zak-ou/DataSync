package com.datasync.security.authorization;

import org.junit.jupiter.api.Test;

import static com.datasync.organization.OrganizationRole.*;
import static com.datasync.security.authorization.Permission.*;
import static org.assertj.core.api.Assertions.*;

class RolePermissionMappingTest {
    @Test
    void grantsOnlyExplicitPermissionsAndReservesOwnershipTransfer() {
        assertThat(RolePermissionMapping.permissions(VIEWER))
                .contains(PROJECT_READ, CONFLICT_READ, DOCUMENT_READ)
                .doesNotContain(SYNC_PUSH, SYNC_PULL, CONFLICT_RESOLVE, DEVICE_MANAGE);
        assertThat(RolePermissionMapping.permissions(DEVELOPER))
                .contains(SYNC_PUSH, SYNC_PULL, DEVICE_PROVISION)
                .doesNotContain(MEMBER_UPDATE, API_KEY_MANAGE, PROJECT_CREATE);
        assertThat(RolePermissionMapping.permissions(ADMIN)).contains(API_KEY_MANAGE, AUDIT_READ)
                .doesNotContain(ORGANIZATION_TRANSFER_OWNERSHIP);
        assertThat(RolePermissionMapping.permissions(OWNER)).contains(ORGANIZATION_TRANSFER_OWNERSHIP);
        assertThatThrownBy(() -> RolePermissionMapping.permissions(VIEWER).add(API_KEY_MANAGE))
                .isInstanceOf(UnsupportedOperationException.class);
    }
}
