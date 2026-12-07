package com.datasync.project.service;

import com.datasync.common.response.PageResponse;
import com.datasync.project.dto.CreateProjectRequest;
import com.datasync.project.dto.ProjectResponse;
import com.datasync.project.dto.UpdateProjectRequest;
import com.datasync.project.entity.Project;
import com.datasync.project.mapper.ProjectMapper;
import com.datasync.project.repository.ProjectRepository;
import com.datasync.security.service.CurrentUserService;
import jakarta.persistence.EntityManager;
import com.datasync.security.authorization.AuthorizationService;
import org.springframework.jdbc.core.simple.JdbcClient;
import java.util.UUID;
import static com.datasync.security.authorization.Permission.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ProjectService {
    private static final Sort PROJECT_ORDER = Sort.by(Sort.Direction.DESC, "createdAt", "id");

    private final ProjectRepository projects;
    private final ProjectAccessService access;
    private final CurrentUserService currentUser;
    private final EntityManager entities;
    private final AuthorizationService authorization;
    private final JdbcClient jdbc;

    @Transactional
    public ProjectResponse createProject(CreateProjectRequest request) {
        var user = currentUser.requireCurrentUser();
        UUID personal = jdbc.sql("select ensure_personal_organization(:user)").param("user", user.getId())
                .query(UUID.class).single();
        return createProject(personal, request);
    }

    @Transactional
    public ProjectResponse createProject(UUID organizationId, CreateProjectRequest request) {
        authorization.requireOrganizationPermission(organizationId, PROJECT_CREATE);
        var project = projects.saveAndFlush(new Project(request.name(), request.description(),
                currentUser.requireCurrentUser(), organizationId));
        entities.refresh(project);
        return ProjectMapper.toResponse(project);
    }

    public PageResponse<ProjectResponse> getMyProjects(int page, int size) {
        if (page < 0 || size < 1 || size > 100 || (long) page * size > Integer.MAX_VALUE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid project pagination");
        }
        return PageResponse.from(projects.findVisibleProjects(currentUser.requireCurrentUser().getId(),
                PageRequest.of(page, size)).map(ProjectMapper::toResponse));
    }

    public PageResponse<ProjectResponse> getOrganizationProjects(UUID organizationId, int page, int size) {
        authorization.requireOrganizationPermission(organizationId, PROJECT_READ);
        if (page < 0 || size < 1 || size > 100 || (long) page * size > Integer.MAX_VALUE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid project pagination");
        }
        return PageResponse.from(projects.findAllByOrganizationId(organizationId, PageRequest.of(page, size, PROJECT_ORDER))
                .map(ProjectMapper::toResponse));
    }

    public ProjectResponse getProject(UUID projectId) {
        return ProjectMapper.toResponse(access.requireAccessibleProject(projectId, PROJECT_READ));
    }

    @Transactional
    public ProjectResponse updateProject(UUID projectId, UpdateProjectRequest request) {
        if (request.name() == null && !request.descriptionPresent()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Provide project metadata to update");
        }
        Project project = access.lockAccessibleProject(projectId);
        entities.refresh(project);
        if (request.name() != null) {
            project.rename(request.name());
        }
        if (request.descriptionPresent()) {
            project.changeDescription(request.description());
        }
        projects.flush();
        entities.refresh(project);
        return ProjectMapper.toResponse(project);
    }
}
