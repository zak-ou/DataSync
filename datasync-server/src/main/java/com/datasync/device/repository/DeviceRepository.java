package com.datasync.device.repository;

import com.datasync.device.entity.Device;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface DeviceRepository extends JpaRepository<Device, UUID> {

    Page<Device> findAllByProjectId(UUID projectId, Pageable pageable);

    Optional<Device> findByIdAndProjectId(UUID deviceId, UUID projectId);

    boolean existsByIdAndProjectId(UUID deviceId, UUID projectId);

    long countByProjectId(UUID projectId);

    @Modifying
    @Query("""
            update Device d set d.lastSyncAt = :at
            where d.id = :deviceId and d.project.id = :projectId
                and (d.lastSyncAt is null or d.lastSyncAt < :at)
            """)
    int recordPushExchange(UUID projectId, UUID deviceId, Instant at);
}
