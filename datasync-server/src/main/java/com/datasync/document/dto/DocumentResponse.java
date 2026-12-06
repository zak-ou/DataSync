package com.datasync.document.dto;

import com.fasterxml.jackson.databind.JsonNode;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record DocumentResponse(UUID id, UUID collectionId,
        @Schema(implementation = Map.class, additionalProperties = Schema.AdditionalPropertiesValue.TRUE,
                example = "{\"name\":\"Keyboard\",\"quantity\":20}") JsonNode data,
        Long version, boolean deleted, Instant createdAt, Instant updatedAt) {}
