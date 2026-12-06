package com.datasync.device.dto;

import com.fasterxml.jackson.databind.JsonNode;

final class DeviceRequestFields {
    private DeviceRequestFields() {}

    static String text(JsonNode value) {
        if (value == null || value.isNull()) {
            return null;
        }
        if (!value.isTextual()) {
            throw new IllegalArgumentException("Expected a text device field");
        }
        return value.textValue();
    }
}
