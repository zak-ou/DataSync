package com.datasync.device.service;

import com.datasync.common.response.PageResponse;
import com.datasync.device.dto.DeviceResponse;
import com.datasync.device.dto.RegisterDeviceRequest;
import com.datasync.device.dto.UpdateDeviceRequest;
import com.datasync.device.entity.Device;
import com.datasync.device.mapper.DeviceMapper;
import com.datasync.device.repository.DeviceRepository;
import com.datasync.project.service.ProjectAccessService;
import jakarta.persistence.EntityManager;
import java.util.UUID;
import static com.datasync.security.authorization.Permission.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class DeviceService {
    private static final Sort DEVICE_ORDER = Sort.by(Sort.Direction.DESC, "createdAt", "id");

    private final DeviceRepository devices;
    private final ProjectAccessService access;
    private final EntityManager entities;
    private final com.datasync.security.service.CurrentUserService users;

    @Transactional
    public DeviceResponse registerDevice(UUID projectId, RegisterDeviceRequest request) {
        var project = access.requireAccessibleProject(projectId, DEVICE_MANAGE);
        var device = devices.saveAndFlush(new Device(request.name(), request.platform(), project, users.requireCurrentUser()));
        entities.refresh(device);
        return DeviceMapper.toResponse(device);
    }

    public PageResponse<DeviceResponse> getDevices(UUID projectId, int page, int size) {
        if (page < 0 || size < 1 || size > 100 || (long) page * size > Integer.MAX_VALUE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid device pagination");
        }
        access.requireAccessibleProject(projectId, DEVICE_READ);
        return PageResponse.from(devices.findAllByProjectId(projectId, PageRequest.of(page, size, DEVICE_ORDER))
                .map(DeviceMapper::toResponse));
    }

    public DeviceResponse getDevice(UUID projectId, UUID deviceId) {
        access.requireAccessibleProject(projectId, DEVICE_READ);
        return DeviceMapper.toResponse(requireDevice(projectId, deviceId));
    }

    @Transactional
    public DeviceResponse updateDevice(UUID projectId, UUID deviceId, UpdateDeviceRequest request) {
        access.requireAccessibleProject(projectId, DEVICE_MANAGE);
        Device device = requireDevice(projectId, deviceId);
        device.rename(request.name());
        devices.flush();
        entities.refresh(device);
        return DeviceMapper.toResponse(device);
    }

    private Device requireDevice(UUID projectId, UUID deviceId) {
        return devices.findByIdAndProjectId(deviceId, projectId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Device not found"));
    }
}
