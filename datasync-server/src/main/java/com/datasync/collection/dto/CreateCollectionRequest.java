package com.datasync.collection.dto;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.JsonNode;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

@Schema(additionalProperties = Schema.AdditionalPropertiesValue.FALSE)
public record CreateCollectionRequest(
        @NotNull @Pattern(regexp = "^[a-z][a-z0-9_]{0,99}$")
        @Schema(example = "products", minLength = 1, maxLength = 100) String name) {

    @JsonCreator(mode = JsonCreator.Mode.PROPERTIES)
    public static CreateCollectionRequest fromJson(@JsonProperty("name") JsonNode name) {
        if (name != null && !name.isNull() && !name.isTextual()) {
            throw new IllegalArgumentException("Expected a text collection name");
        }
        return new CreateCollectionRequest(name == null ? null : name.textValue());
    }

    @JsonAnySetter
    public void rejectUnknownField(String field, JsonNode value) {
        throw new IllegalArgumentException("Unsupported collection field");
    }
}
