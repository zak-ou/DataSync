package com.datasync.security.credential;

import com.datasync.security.authorization.Permission;
import java.util.Arrays;

public enum CredentialScope {
    PUSH("sync:push", Permission.SYNC_PUSH),
    PULL("sync:pull", Permission.SYNC_PULL),
    PROVISION("devices:provision", Permission.DEVICE_PROVISION);

    private final String external;
    private final Permission permission;

    CredentialScope(String external, Permission permission) {
        this.external = external;
        this.permission = permission;
    }

    public String external() {
        return external;
    }

    public Permission permission() {
        return permission;
    }

    public static CredentialScope parse(String value) {
        return Arrays.stream(values()).filter(scope -> scope.external.equals(value)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unknown credential scope"));
    }
}
