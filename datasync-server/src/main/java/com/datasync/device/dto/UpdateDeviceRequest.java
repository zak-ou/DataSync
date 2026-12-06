package com.datasync.device.dto;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.JsonNode;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record UpdateDeviceRequest(
        @NotBlank @Size(max = 100) @Schema(example = "Warehouse Tablet — Sector A") String name) {
    public UpdateDeviceRequest {
        name = name == null ? null : name.strip();
    }

    @JsonCreator(mode = JsonCreator.Mode.PROPERTIES)
    public static UpdateDeviceRequest fromJson(@JsonProperty("name") JsonNode name) {
        return new UpdateDeviceRequest(DeviceRequestFields.text(name));
    }

    @JsonAnySetter
    public void rejectUnknownField(String field, JsonNode value) {
        throw new IllegalArgumentException("Unsupported device update field");
    }
}
