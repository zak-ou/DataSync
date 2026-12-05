package com.datasync.project.repository;

import com.datasync.project.entity.Project;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProjectRepository extends JpaRepository<Project, UUID> {

    Page<Project> findAllByOwnerId(UUID ownerId, Pageable pageable);

    Optional<Project> findByIdAndOwnerId(UUID projectId, UUID ownerId);

    boolean existsByIdAndOwnerId(UUID projectId, UUID ownerId);
}
