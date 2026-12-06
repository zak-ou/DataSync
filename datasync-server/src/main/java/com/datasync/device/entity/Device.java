package com.datasync.device.entity;

import com.datasync.common.entity.AuditableEntity;
import com.datasync.device.enums.DevicePlatform;
import com.datasync.project.entity.Project;
import com.datasync.user.entity.User;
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
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.DynamicUpdate;

@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@DynamicUpdate
@Table(name = "devices")
public class Device extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "platform", nullable = false, length = 16, updatable = false)
    private DevicePlatform platform;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "project_id", nullable = false, updatable = false)
    private Project project;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "registered_by_id", nullable = false, updatable = false)
    private User registeredBy;

    @Column(name = "last_sync_at", nullable = true)
    private Instant lastSyncAt;

    public Device(String name, DevicePlatform platform, Project project, User registeredBy) {
        this.name = name;
        this.platform = platform;
        this.project = project;
        this.registeredBy = registeredBy;
    }

    public void rename(String name) {
        this.name = name;
    }
}
