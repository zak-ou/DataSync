package com.datasync.project.dto;

import java.time.Instant;
import java.util.UUID;

public record ProjectResponse(UUID id, String name, String description, UUID ownerId,
        Instant createdAt, Instant updatedAt, UUID organizationId) {}
