package com.datasync.sync.entity;

import com.datasync.conflict.ConflictPushResult;
import com.datasync.collection.entity.SyncCollection;
import com.datasync.device.entity.Device;
import com.datasync.project.entity.Project;
import com.datasync.sync.enums.OperationStatus;
import com.datasync.sync.enums.OperationType;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.springframework.data.domain.Persistable;

@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "sync_operations")
public class SyncOperation implements Persistable<UUID> {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "project_id", nullable = false)
    private Project project;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "device_id", nullable = false)
    private Device device;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "collection_id", nullable = false)
    private SyncCollection collection;

    @Column(name = "document_id", nullable = false)
    private UUID documentId;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 16)
    private OperationType type;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "payload", nullable = true, columnDefinition = "jsonb")
    private JsonNode payload;

    @Column(name = "base_version", nullable = true)
    private Long baseVersion;

    @Column(name = "result_version", nullable = true)
    private Long resultVersion;

    @Column(name = "request_fingerprint", length = 64, updatable = false)
    private String requestFingerprint;

    @Column(name = "fingerprint_version", updatable = false)
    private Integer fingerprintVersion;

    @Column(name = "current_version")
    private Long currentVersion;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "conflict_result", columnDefinition = "jsonb")
    private ConflictPushResult conflictResult;

    public void storeConflictResult(ConflictPushResult result) {
        conflictResult = result;
    }

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private OperationStatus status = OperationStatus.PENDING;

    @Column(name = "error_code", nullable = true, length = 64)
    private String errorCode;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "processed_at", nullable = true)
    private Instant processedAt;

    public SyncOperation(UUID id, Device device, SyncCollection collection, UUID documentId,
            OperationType type, JsonNode payload, Long baseVersion) {
        this.id = id;
        this.device = device;
        this.project = device.getProject();
        this.collection = collection;
        this.documentId = documentId;
        this.type = type;
        this.payload = payload;
        this.baseVersion = baseVersion;
    }

    @PrePersist
    protected void onCreate() {
        createdAt = Instant.now();
    }

    public void complete(OperationStatus outcome, Long version, String error, Instant at) {
        this.status = outcome;
        this.resultVersion = version;
        this.errorCode = error;
        this.processedAt = at;
    }

    public void complete(OperationStatus outcome, Long result, Long current, String error, Instant at) {
        complete(outcome, result, error, at);
        this.currentVersion = current;
    }

    public SyncOperation(UUID id, Device device, SyncCollection collection, UUID documentId,
            OperationType type, JsonNode payload, Long baseVersion, String fingerprint, int fingerprintVersion) {
        this(id, device, collection, documentId, type, payload, baseVersion);
        this.requestFingerprint = fingerprint;
        this.fingerprintVersion = fingerprintVersion;
    }

    @Override
    @Transient
    public boolean isNew() {
        return createdAt == null;
    }
}
