package com.datasync.sync.dto;

import com.datasync.sync.enums.OperationType;
import com.fasterxml.jackson.databind.JsonNode;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.Map;
import java.util.UUID;

@Schema(additionalProperties = Schema.AdditionalPropertiesValue.FALSE)
public record PushOperationRequest(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED,
                description = "Client-generated UUID. Retain it when retrying the same mutation.") UUID operationId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID collectionId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID documentId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) OperationType type,
        @Schema(nullable = true, minimum = "0") Long baseVersion,
        @Schema(implementation = Map.class, nullable = true, additionalProperties = Schema.AdditionalPropertiesValue.TRUE)
        JsonNode data) {}
