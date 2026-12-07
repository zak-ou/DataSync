package com.datasync.collection.entity;

import com.datasync.common.entity.AuditableEntity;
import com.datasync.conflict.ResolutionStrategy;
import com.datasync.project.entity.Project;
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
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "collections", uniqueConstraints =
        @UniqueConstraint(name = "uk_collection_project_name", columnNames = {"project_id", "name"}))
public class SyncCollection extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "name", nullable = false, length = 100, updatable = false)
    private String name;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "project_id", nullable = false, updatable = false)
    private Project project;

    @Enumerated(EnumType.STRING)
    @Column(name = "conflict_resolution_strategy", nullable = false, length = 30)
    private ResolutionStrategy conflictResolutionStrategy = ResolutionStrategy.MANUAL;

    public void changeConflictResolutionStrategy(ResolutionStrategy strategy) {
        conflictResolutionStrategy = java.util.Objects.requireNonNull(strategy);
    }

    public SyncCollection(String name, Project project) {
        this.name = name;
        this.project = project;
    }
}
