package com.datasync.security.principal;

import com.fasterxml.jackson.annotation.JsonIgnore;
import java.util.UUID;
import org.springframework.security.core.userdetails.User;

public class DataSyncPrincipal extends User {
    private final UUID userId;

    public DataSyncPrincipal(com.datasync.user.entity.User user) {
        super(user.getEmail(), user.getPasswordHash(), java.util.List.of(
                new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_" + user.getRole().name())));
        this.userId = user.getId();
    }

    public UUID userId() {
        return userId;
    }

    @Override
    @JsonIgnore
    public String getPassword() {
        return super.getPassword();
    }
}
