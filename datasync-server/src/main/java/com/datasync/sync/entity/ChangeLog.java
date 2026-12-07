package com.datasync.sync.entity;

import com.datasync.collection.entity.SyncCollection;
import com.datasync.project.entity.Project;
import com.datasync.sync.enums.OperationType;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Immutable
@Table(name = "change_log", uniqueConstraints =
        @UniqueConstraint(name = "uk_change_log_project_cursor", columnNames = {"project_id", "cursor"}))
public class ChangeLog {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "cursor", nullable = false, updatable = false)
    private Long cursor;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "project_id", nullable = false, updatable = false)
    private Project project;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "collection_id", nullable = false, updatable = false)
    private SyncCollection collection;

    @Column(name = "document_id", nullable = false, updatable = false)
    private UUID documentId;

    @Enumerated(EnumType.STRING)
    @Column(name = "operation_type", nullable = false, updatable = false, length = 16)
    private OperationType operationType;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "snapshot", nullable = true, updatable = false, columnDefinition = "jsonb")
    private JsonNode snapshot;

    @Column(name = "version", nullable = false, updatable = false)
    private Long version;

    @Column(name = "bootstrap", nullable = false, updatable = false)
    private boolean bootstrap;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    public ChangeLog(Long cursor, Project project, SyncCollection collection, UUID documentId,
            OperationType operationType, JsonNode snapshot, Long version) {
        this.cursor = cursor;
        this.project = project;
        this.collection = collection;
        this.documentId = documentId;
        this.operationType = operationType;
        this.snapshot = snapshot == null ? null : snapshot.deepCopy();
        this.version = version;
    }

    public JsonNode getSnapshot() {
        return snapshot == null ? null : snapshot.deepCopy();
    }

    @PrePersist
    protected void onCreate() {
        createdAt = Instant.now();
    }
}
