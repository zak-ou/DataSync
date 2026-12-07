package com.datasync.sync.changelog;

import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface ProjectSyncStateRepository extends Repository<ProjectSyncState, UUID> {
    java.util.Optional<ProjectSyncState> findById(UUID projectId);
}
