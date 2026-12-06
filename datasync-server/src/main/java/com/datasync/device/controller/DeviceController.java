package com.datasync.device.controller;

import com.datasync.common.response.PageResponse;
import com.datasync.device.dto.DeviceResponse;
import com.datasync.device.dto.RegisterDeviceRequest;
import com.datasync.device.dto.UpdateDeviceRequest;
import com.datasync.device.service.DeviceService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/projects/{projectId}/devices")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@ApiResponse(responseCode = "400", description = "Invalid request")
@ApiResponse(responseCode = "401", description = "Missing or invalid platform identity")
@ApiResponse(responseCode = "404", description = "Project or device absent or inaccessible")
@ApiResponse(responseCode = "500", description = "Unexpected server error")
public class DeviceController {
    private final DeviceService devices;

    @PostMapping
    @Operation(summary = "Register a device in an owned project")
    @ApiResponse(responseCode = "201", description = "Device registered, with its URI in Location")
    public ResponseEntity<DeviceResponse> register(@PathVariable UUID projectId,
            @Valid @RequestBody RegisterDeviceRequest request) {
        var device = devices.registerDevice(projectId, request);
        var location = URI.create("/api/v1/projects/" + projectId + "/devices/" + device.id());
        return ResponseEntity.created(location).body(device);
    }

    @GetMapping
    @Operation(summary = "List devices in an owned project", description = "Page starts at 0. Size is 1 to 100.")
    @ApiResponse(responseCode = "200", description = "Page of devices")
    public PageResponse<DeviceResponse> list(@PathVariable UUID projectId, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return devices.getDevices(projectId, page, size);
    }

    @GetMapping("/{deviceId}")
    @Operation(summary = "Read a device within its project")
    @ApiResponse(responseCode = "200", description = "Device details")
    public DeviceResponse get(@PathVariable UUID projectId, @PathVariable UUID deviceId) {
        return devices.getDevice(projectId, deviceId);
    }

    @PatchMapping("/{deviceId}")
    @Operation(summary = "Rename a device within its project")
    @ApiResponse(responseCode = "200", description = "Renamed device")
    public DeviceResponse update(@PathVariable UUID projectId, @PathVariable UUID deviceId,
            @Valid @RequestBody UpdateDeviceRequest request) {
        return devices.updateDevice(projectId, deviceId, request);
    }
}
