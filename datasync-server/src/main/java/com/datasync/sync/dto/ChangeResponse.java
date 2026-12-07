package com.datasync.sync.dto;

import com.datasync.sync.enums.OperationType;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;
import java.util.UUID;

public record ChangeResponse(long cursor, UUID collectionId, UUID documentId, OperationType operationType,
        long version, @JsonInclude(JsonInclude.Include.ALWAYS) JsonNode snapshot, Instant createdAt) {}
