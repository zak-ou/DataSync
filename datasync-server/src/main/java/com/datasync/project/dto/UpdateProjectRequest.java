package com.datasync.project.dto;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.databind.JsonNode;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;

public class UpdateProjectRequest {
    @Size(max = 100)
    private String name;

    @Size(max = 500)
    private String description;

    private boolean descriptionPresent;

    @JsonSetter("name")
    @Schema(implementation = String.class, maxLength = 100, example = "Field Inventory")
    public void readName(JsonNode value) {
        if (value == null || !value.isTextual() || value.textValue().isBlank()) {
            throw new IllegalArgumentException("Expected a nonblank project name");
        }
        name = value.textValue().strip();
    }

    @JsonSetter("description")
    @Schema(implementation = String.class, maxLength = 500, nullable = true, example = "Offline inventory")
    public void readDescription(JsonNode value) {
        if (value != null && !value.isNull() && !value.isTextual()) {
            throw new IllegalArgumentException("Expected a project description or null");
        }
        description = value == null ? null : value.textValue();
        descriptionPresent = true;
    }

    @JsonAnySetter
    public void rejectUnknownField(String field, JsonNode value) {
        throw new IllegalArgumentException("Unsupported project field");
    }

    public String name() {
        return name;
    }

    public String description() {
        return description;
    }

    public boolean descriptionPresent() {
        return descriptionPresent;
    }
}
