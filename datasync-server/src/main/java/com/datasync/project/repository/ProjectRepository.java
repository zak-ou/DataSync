package com.datasync.project.repository;

import jakarta.persistence.LockModeType;
import com.datasync.project.entity.Project;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface ProjectRepository extends JpaRepository<Project, UUID> {

    Page<Project> findAllByOwnerId(UUID ownerId, Pageable pageable);

    Optional<Project> findByIdAndOwnerId(UUID projectId, UUID ownerId);

    boolean existsByIdAndOwnerId(UUID projectId, UUID ownerId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Project p where p.id = :projectId and p.owner.id = :ownerId")
    Optional<Project> findOwnedForUpdate(UUID projectId, UUID ownerId);
}
