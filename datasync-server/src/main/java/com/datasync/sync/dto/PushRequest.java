package com.datasync.sync.dto;

import com.fasterxml.jackson.databind.JsonNode;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.util.UUID;

@Schema(additionalProperties = Schema.AdditionalPropertiesValue.FALSE)
public record PushRequest(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID deviceId,
        @ArraySchema(schema = @Schema(implementation = PushOperationRequest.class), minItems = 1,
                arraySchema = @Schema(requiredMode = Schema.RequiredMode.REQUIRED))
        List<JsonNode> operations) {}
