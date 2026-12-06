package com.datasync.device.dto;

import com.datasync.device.enums.DevicePlatform;
import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.JsonNode;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record RegisterDeviceRequest(
        @NotBlank @Size(max = 100) @Schema(example = "Warehouse Tablet 01") String name,
        @NotNull DevicePlatform platform) {
    public RegisterDeviceRequest {
        name = name == null ? null : name.strip();
    }

    @JsonCreator
    public static RegisterDeviceRequest fromJson(@JsonProperty("name") JsonNode name,
            @JsonProperty("platform") JsonNode platform) {
        return new RegisterDeviceRequest(DeviceRequestFields.text(name),
                platform == null || platform.isNull() ? null : DevicePlatform.valueOf(DeviceRequestFields.text(platform)));
    }

    @JsonAnySetter
    public void rejectUnknownField(String field, JsonNode value) {
        throw new IllegalArgumentException("Unsupported device registration field");
    }
}
