package com.datasync.conflict;

import com.datasync.document.entity.Document;
import com.datasync.sync.dto.PushOperationRequest;
import com.datasync.sync.entity.ChangeLog;
import com.datasync.sync.entity.SyncOperation;
import com.datasync.sync.enums.OperationType;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import jakarta.persistence.*;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "sync_conflicts")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SyncConflict {
    @Id
    private UUID id;

    private UUID projectId;

    private UUID collectionId;

    private UUID deviceId;

    private UUID operationId;

    private UUID documentId;

    @Enumerated(EnumType.STRING)
    @Column(length = 32)
    private ConflictType conflictType;

    @Enumerated(EnumType.STRING)
    @Column(length = 16)
    private OperationType operationType;

    @Enumerated(EnumType.STRING)
    @Column(length = 30)
    private ResolutionStrategy strategy;

    @Enumerated(EnumType.STRING)
    @Column(length = 24)
    private ConflictStatus status;

    private Long baseVersion;

    private long serverVersion;

    private boolean serverDeleted;

    private Boolean baseDeleted;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private JsonNode baseSnapshot;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private JsonNode serverSnapshot;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private JsonNode clientSnapshot;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private JsonNode conflictingFields;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private JsonNode resolvedSnapshot;

    private Long resolvedVersion;

    private String resolutionReason;

    private UUID resolvedBy;

    private Instant createdAt;

    private Instant resolvedAt;

    private UUID resolutionId;

    private String resolutionFingerprint;

    SyncConflict(SyncOperation operation, PushOperationRequest request, Document document, ConflictType type,
            ResolutionStrategy selected, ChangeLog base, ConflictResolutionResult result) {
        id = UUID.randomUUID();
        projectId = operation.getProject().getId();
        collectionId = request.collectionId();
        deviceId = operation.getDevice().getId();
        operationId = request.operationId();
        documentId = document.getId();
        conflictType = type;
        operationType = request.type();
        strategy = selected;
        status = ConflictStatus.PENDING;
        baseVersion = request.baseVersion();
        serverVersion = document.getVersion();
        serverDeleted = document.isDeleted();
        baseDeleted = base == null ? null : base.getOperationType() == OperationType.DELETE;
        baseSnapshot = base == null || Boolean.TRUE.equals(baseDeleted) ? null : base.getSnapshot();
        serverSnapshot = serverDeleted ? null : document.getData().deepCopy();
        clientSnapshot = request.data() == null ? null : request.data().deepCopy();
        var paths = JsonNodeFactory.instance.arrayNode();
        result.fields().forEach(paths::add);
        conflictingFields = paths;
        resolutionReason = result.reason();
        createdAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
    }

    void finish(ConflictStatus terminal, Document document, UUID actor, String reason,
            UUID requestId, String fingerprint) {
        status = terminal;
        if (document != null) {
            resolvedSnapshot = document.isDeleted() ? null : document.getData().deepCopy();
            resolvedVersion = document.getVersion();
        }
        resolutionReason = reason;
        resolvedBy = actor;
        resolutionId = requestId;
        resolutionFingerprint = fingerprint;
        resolvedAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
    }
}
