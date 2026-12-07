package com.datasync.sync.changelog;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "project_sync_state")
public class ProjectSyncState {
    @Id
    @Column(name = "project_id")
    private UUID projectId;

    @Column(name = "last_cursor", nullable = false)
    private long lastCursor;
}
