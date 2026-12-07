package com.datasync.conflict;

import com.datasync.sync.enums.OperationType;
import java.time.Instant;
import java.util.UUID;

public record ConflictSummary(UUID id, UUID projectId, UUID collectionId, UUID deviceId,
        UUID operationId, UUID documentId, ConflictType conflictType, OperationType operationType,
        ResolutionStrategy strategy, ConflictStatus status, Long baseVersion, long serverVersion, Instant createdAt) {
    static ConflictSummary of(SyncConflict row) {
        return new ConflictSummary(row.getId(), row.getProjectId(), row.getCollectionId(), row.getDeviceId(),
                row.getOperationId(), row.getDocumentId(), row.getConflictType(), row.getOperationType(), row.getStrategy(),
                row.getStatus(), row.getBaseVersion(), row.getServerVersion(), row.getCreatedAt());
    }
}
