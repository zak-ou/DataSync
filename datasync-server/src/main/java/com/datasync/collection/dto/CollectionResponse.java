package com.datasync.collection.dto;

import java.time.Instant;
import java.util.UUID;

public record CollectionResponse(UUID id, UUID projectId, String name, Instant createdAt, Instant updatedAt) {}
