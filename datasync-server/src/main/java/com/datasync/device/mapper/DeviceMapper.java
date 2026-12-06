package com.datasync.device.mapper;

import com.datasync.device.dto.DeviceResponse;
import com.datasync.device.entity.Device;

public final class DeviceMapper {
    private DeviceMapper() {}

    public static DeviceResponse toResponse(Device device) {
        return new DeviceResponse(device.getId(), device.getProject().getId(), device.getName(), device.getPlatform(),
                device.getRegisteredBy().getId(), device.getLastSyncAt(), device.getCreatedAt(), device.getUpdatedAt());
    }
}
