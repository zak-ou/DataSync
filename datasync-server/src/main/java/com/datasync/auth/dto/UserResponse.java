package com.datasync.auth.dto;

import com.datasync.user.enums.UserRole;
import java.time.Instant;
import java.util.UUID;

public record UserResponse(UUID id,
        String name,
        String email,
        UserRole role,
        Instant createdAt) {}
