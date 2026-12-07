package com.datasync.sync.repository;

import com.datasync.sync.entity.ChangeLog;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ChangeLogRepository extends JpaRepository<ChangeLog, UUID> {

    Slice<ChangeLog> findByProjectIdAndCursorGreaterThanOrderByCursorAsc(
            UUID projectId, Long cursor, Pageable pageable);

    Optional<ChangeLog> findFirstByProjectIdOrderByCursorDesc(UUID projectId);

    List<ChangeLog> findByProjectIdAndCollection_IdAndDocumentIdAndVersionOrderByCursorDesc(
            UUID projectId, UUID collectionId, UUID documentId, Long version);
}
