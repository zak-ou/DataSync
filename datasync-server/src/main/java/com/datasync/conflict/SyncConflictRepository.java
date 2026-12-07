package com.datasync.conflict;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface SyncConflictRepository extends JpaRepository<SyncConflict, UUID> {
    Optional<SyncConflict> findByIdAndProjectId(UUID id, UUID projectId);

    boolean existsByResolutionId(UUID resolutionId);

    long countByStatus(ConflictStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<SyncConflict> findLockedByIdAndProjectId(UUID id, UUID projectId);

    @Query("""
            select new com.datasync.conflict.ConflictSummary(c.id, c.projectId, c.collectionId, c.deviceId,
                c.operationId, c.documentId, c.conflictType, c.operationType, c.strategy, c.status,
                c.baseVersion, c.serverVersion, c.createdAt)
            from SyncConflict c where c.projectId = :projectId
                and (:status is null or c.status = :status)
                and (cast(:collectionId as uuid) is null or c.collectionId = :collectionId)
                and (cast(:documentId as uuid) is null or c.documentId = :documentId)
                and (:conflictType is null or c.conflictType = :conflictType)
                and (:strategy is null or c.strategy = :strategy)
            """)
    Page<ConflictSummary> list(UUID projectId, ConflictStatus status, UUID collectionId, UUID documentId,
            ConflictType conflictType, ResolutionStrategy strategy, Pageable pageable);
}
