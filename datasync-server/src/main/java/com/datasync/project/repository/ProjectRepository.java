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

    Page<Project> findAllByOrganizationId(UUID organizationId, Pageable pageable);

    @Query(value = """
            select p.* from projects p join organizations o on o.id = p.organization_id
            join organization_members m on m.organization_id = o.id
            where m.user_id = :userId and o.status = 'ACTIVE'
            order by p.created_at desc, p.id desc
            """, countQuery = """
            select count(*) from projects p join organizations o on o.id = p.organization_id
            join organization_members m on m.organization_id = o.id
            where m.user_id = :userId and o.status = 'ACTIVE'
            """, nativeQuery = true)
    Page<Project> findVisibleProjects(UUID userId, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Project p where p.id = :projectId")
    Optional<Project> findForUpdate(UUID projectId);
}
