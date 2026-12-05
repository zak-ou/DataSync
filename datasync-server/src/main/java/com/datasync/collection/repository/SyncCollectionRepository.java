package com.datasync.collection.repository;

import com.datasync.collection.entity.SyncCollection;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SyncCollectionRepository extends JpaRepository<SyncCollection, UUID> {

    Page<SyncCollection> findAllByProjectId(UUID projectId, Pageable pageable);

    Optional<SyncCollection> findByIdAndProjectId(UUID collectionId, UUID projectId);

    Optional<SyncCollection> findByProjectIdAndName(UUID projectId, String name);

    boolean existsByProjectIdAndName(UUID projectId, String name);
}
