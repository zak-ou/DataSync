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
import java.util.UUID;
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

    @Transactional
    public ProjectResponse createProject(CreateProjectRequest request) {
        var project = projects.saveAndFlush(new Project(request.name(), request.description(),
                currentUser.requireCurrentUser()));
        entities.refresh(project);
        return ProjectMapper.toResponse(project);
    }

    public PageResponse<ProjectResponse> getMyProjects(int page, int size) {
        if (page < 0 || size < 1 || size > 100 || (long) page * size > Integer.MAX_VALUE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid project pagination");
        }
        return PageResponse.from(projects.findAllByOwnerId(currentUser.requireCurrentUser().getId(),
                PageRequest.of(page, size, PROJECT_ORDER)).map(ProjectMapper::toResponse));
    }

    public ProjectResponse getProject(UUID projectId) {
        return ProjectMapper.toResponse(access.requireOwnedProject(projectId));
    }

    @Transactional
    public ProjectResponse updateProject(UUID projectId, UpdateProjectRequest request) {
        if (request.name() == null && !request.descriptionPresent()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Provide project metadata to update");
        }
        Project project = access.lockOwnedProject(projectId);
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
