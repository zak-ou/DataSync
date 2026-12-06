package com.datasync.device.dto;

import com.datasync.device.enums.DevicePlatform;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

public record DeviceResponse(UUID id, UUID projectId, String name, DevicePlatform platform, UUID registeredBy,
        @Schema(nullable = true, description = "Server time of the last processed Push exchange") Instant lastSyncAt,
        Instant createdAt, Instant updatedAt) {}
