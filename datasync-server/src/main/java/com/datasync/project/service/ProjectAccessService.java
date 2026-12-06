package com.datasync.project.service;

import com.datasync.project.entity.Project;
import com.datasync.project.repository.ProjectRepository;
import com.datasync.security.service.CurrentUserService;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY)
public class ProjectAccessService {
    private final ProjectRepository projects;
    private final CurrentUserService currentUser;

    public Project requireOwnedProject(UUID projectId) {
        return projects.findByIdAndOwnerId(projectId, currentUser.requireCurrentUser().getId())
                .orElseThrow(this::notFound);
    }

    public Project lockOwnedProject(UUID projectId) {
        return projects.findOwnedForUpdate(projectId, currentUser.requireCurrentUser().getId())
                .orElseThrow(this::notFound);
    }

    private ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Project not found");
    }
}
