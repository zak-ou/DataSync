package com.datasync.device.repository;

import com.datasync.device.entity.Device;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DeviceRepository extends JpaRepository<Device, UUID> {

    Page<Device> findAllByProjectId(UUID projectId, Pageable pageable);

    Optional<Device> findByIdAndProjectId(UUID deviceId, UUID projectId);

    boolean existsByIdAndProjectId(UUID deviceId, UUID projectId);

    long countByProjectId(UUID projectId);
}
