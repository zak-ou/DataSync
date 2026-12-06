package com.datasync.document.repository;

import com.datasync.document.entity.Document;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DocumentRepository extends JpaRepository<Document, UUID> {

    Optional<Document> findByIdAndCollection_IdAndCollection_Project_Id(
            UUID id, UUID collectionId, UUID projectId);

    Optional<Document> findByIdAndCollection_IdAndCollection_Project_IdAndDeletedFalse(
            UUID id, UUID collectionId, UUID projectId);

    Page<Document> findAllByCollection_IdAndCollection_Project_IdAndDeletedFalse(
            UUID collectionId, UUID projectId, Pageable pageable);

    Page<Document> findAllByCollection_IdAndCollection_Project_Id(
            UUID collectionId, UUID projectId, Pageable pageable);
}
