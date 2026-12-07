package com.datasync.device.service;

import com.datasync.device.dto.RegisterDeviceRequest;
import com.datasync.device.dto.UpdateDeviceRequest;
import com.datasync.device.entity.Device;
import com.datasync.device.enums.DevicePlatform;
import com.datasync.device.repository.DeviceRepository;
import com.datasync.project.entity.Project;
import com.datasync.project.service.ProjectAccessService;
import com.datasync.user.entity.User;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import static com.datasync.security.authorization.Permission.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DeviceServiceTest {
    @Mock DeviceRepository devices;
    @Mock ProjectAccessService access;
    @Mock EntityManager entities;
    @Mock com.datasync.security.service.CurrentUserService users;
    @InjectMocks DeviceService service;

    private final UUID projectId = UUID.randomUUID();
    private final UUID ownerId = UUID.randomUUID();
    private final UUID deviceId = UUID.randomUUID();
    private final User owner = new User("Owner", "owner@example.invalid", "fixture-hash");
    private final Project project = new Project("Warehouse", null, owner);
    private final Device device = new Device("Tablet", DevicePlatform.ANDROID, project, owner);

    @BeforeEach
    void assignFixtureIds() {
        ReflectionTestUtils.setField(owner, "id", ownerId);
        ReflectionTestUtils.setField(project, "id", projectId);
        ReflectionTestUtils.setField(device, "id", deviceId);
    }

    @Test
    void registersNormalizedDeviceForAuthenticatedOwnerAndProject() {
        when(access.requireAccessibleProject(projectId, DEVICE_MANAGE)).thenReturn(project);
        when(users.requireCurrentUser()).thenReturn(owner);
        when(devices.saveAndFlush(any(Device.class))).thenAnswer(call -> {
            Device stored = call.getArgument(0);
            assertThat(stored.getProject()).isSameAs(project);
            assertThat(stored.getRegisteredBy()).isSameAs(owner);
            ReflectionTestUtils.setField(stored, "id", deviceId);
            return stored;
        });

        var result = service.registerDevice(projectId, new RegisterDeviceRequest("  Tablet  ", DevicePlatform.IOS));

        assertThat(result.id()).isEqualTo(deviceId);
        assertThat(result.projectId()).isEqualTo(projectId);
        assertThat(result.registeredBy()).isEqualTo(ownerId);
        assertThat(result.name()).isEqualTo("Tablet");
        assertThat(result.platform()).isEqualTo(DevicePlatform.IOS);
        assertThat(result.lastSyncAt()).isNull();
    }

    @Test
    void usesProjectScopeForListAndDetail() {
        var page = PageRequest.of(0, 20, Sort.by(Sort.Direction.DESC, "createdAt", "id"));
        when(devices.findAllByProjectId(projectId, page)).thenReturn(new PageImpl<>(List.of(device), page, 1));
        when(devices.findByIdAndProjectId(deviceId, projectId)).thenReturn(Optional.of(device));

        var result = service.getDevices(projectId, 0, 20);
        assertThat(result.totalElements()).isOne();
        assertThat(result.content()).containsExactly(service.getDevice(projectId, deviceId));
        verify(access, times(2)).requireAccessibleProject(projectId, DEVICE_READ);
    }

    @Test
    void rejectsMissingOrInaccessibleProjectBeforeAccessingDevices() {
        when(access.requireAccessibleProject(eq(projectId), any()))
                .thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "Project not found"));
        assertNotFound(() -> service.registerDevice(projectId, new RegisterDeviceRequest("Tablet", DevicePlatform.WEB)));
        assertNotFound(() -> service.getDevices(projectId, 0, 20));
        assertNotFound(() -> service.getDevice(projectId, deviceId));
        assertNotFound(() -> service.updateDevice(projectId, deviceId, new UpdateDeviceRequest("New")));
        verifyNoInteractions(devices);
    }

    @Test
    void rejectsDeviceOutsideProjectScope() {
        when(devices.findByIdAndProjectId(deviceId, projectId)).thenReturn(Optional.empty());
        assertNotFound(() -> service.getDevice(projectId, deviceId));
        assertNotFound(() -> service.updateDevice(projectId, deviceId, new UpdateDeviceRequest("New")));
    }

    @Test
    void renamesAndPreservesDeviceMetadata() {
        Instant synchronizedAt = Instant.parse("2026-01-01T10:00:00Z");
        ReflectionTestUtils.setField(device, "lastSyncAt", synchronizedAt);
        when(devices.findByIdAndProjectId(deviceId, projectId)).thenReturn(Optional.of(device));

        var result = service.updateDevice(projectId, deviceId, new UpdateDeviceRequest("  New name  "));

        assertThat(result.name()).isEqualTo("New name");
        assertThat(result.lastSyncAt()).isEqualTo(synchronizedAt);
        assertThat(result.id()).isEqualTo(deviceId);
        assertThat(result.projectId()).isEqualTo(projectId);
        assertThat(result.registeredBy()).isEqualTo(ownerId);
        assertThat(result.platform()).isEqualTo(DevicePlatform.ANDROID);
        verify(devices).flush();
        verify(entities).refresh(device);
    }

    private void assertNotFound(ThrowingCallable request) {
        assertThatThrownBy(request).isInstanceOfSatisfying(ResponseStatusException.class,
                ex -> assertThat(ex.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
    }
}
