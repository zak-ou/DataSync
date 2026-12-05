package com.datasync.sync.repository;

import com.datasync.sync.entity.SyncOperation;
import com.datasync.sync.enums.OperationStatus;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SyncOperationRepository extends JpaRepository<SyncOperation, UUID> {

    Optional<SyncOperation> findByIdAndProjectId(UUID id, UUID projectId);

    Optional<SyncOperation> findByIdAndProjectIdAndDeviceId(UUID id, UUID projectId, UUID deviceId);

    Page<SyncOperation> findAllByProjectIdAndStatus(
            UUID projectId, OperationStatus status, Pageable pageable);

    Page<SyncOperation> findAllByDeviceIdAndProjectId(
            UUID deviceId, UUID projectId, Pageable pageable);

    long countByProjectIdAndStatus(UUID projectId, OperationStatus status);
}
