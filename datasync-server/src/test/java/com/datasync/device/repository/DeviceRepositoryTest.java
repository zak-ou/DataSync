package com.datasync.device.repository;

import com.datasync.device.entity.Device;
import com.datasync.device.enums.DevicePlatform;
import com.datasync.project.entity.Project;
import com.datasync.support.RepositoryTest;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DeviceRepositoryTest extends RepositoryTest {

    @Autowired
    private DeviceRepository repository;

    @Test
    void scopesDeviceLookupsAndCountsToProject() {
        var a = fixtures.project();
        var b = fixtures.project();
        var device = fixtures.device(a);
        fixtures.device(b);
        reload();
        assertThat(repository.findAllByProjectId(a.getId(), PageRequest.of(0, 5)).getContent())
                .extracting(Device::getId).containsExactly(device.getId());
        assertThat(repository.countByProjectId(a.getId())).isOne();
        assertThat(repository.findByIdAndProjectId(device.getId(), a.getId())).isPresent();
        assertThat(repository.findByIdAndProjectId(device.getId(), b.getId())).isEmpty();
        assertThat(repository.existsByIdAndProjectId(device.getId(), b.getId())).isFalse();
    }

    @Test
    void rejectsMissingProject() {
        var device = new Device("Scanner", DevicePlatform.ANDROID,
                em.getReference(Project.class, UUID.randomUUID()), fixtures.user());
        assertThatThrownBy(() -> repository.saveAndFlush(device))
                .isInstanceOf(DataIntegrityViolationException.class).hasStackTraceContaining("fk_devices_project");
    }
}
