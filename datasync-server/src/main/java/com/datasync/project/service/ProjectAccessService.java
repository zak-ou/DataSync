package com.datasync.project.service;

import com.datasync.project.entity.Project;
import com.datasync.project.repository.ProjectRepository;
import com.datasync.security.authorization.AuthorizationService;
import com.datasync.security.authorization.Permission;
import com.datasync.security.tenant.TenantContext;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import static com.datasync.security.authorization.AuthorizationService.denied;

@Service
@RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY)
public class ProjectAccessService {
    private final ProjectRepository projects;
    private final AuthorizationService authorization;

    public Project requireAccessibleProject(UUID projectId, Permission permission) {
        Project project = requireProject(projectId);
        authorization.requireProjectPermission(project.getOrganizationId(), projectId, permission);
        return project;
    }

    public TenantContext requirePermission(UUID projectId, Permission permission) {
        return authorization.requireProjectPermission(requireProject(projectId).getOrganizationId(), projectId, permission);
    }

    public void requireSyncDevice(UUID projectId, UUID deviceId, Permission permission) {
        authorization.requireDevice(requirePermission(projectId, permission), deviceId);
    }

    public Project lockAccessibleProject(UUID projectId) {
        requirePermission(projectId, Permission.PROJECT_UPDATE);
        Project project = projects.findForUpdate(projectId).orElseThrow(this::notFound);
        authorization.requireProjectPermission(project.getOrganizationId(), projectId, Permission.PROJECT_UPDATE);
        return project;
    }

    private Project requireProject(UUID projectId) {
        return projects.findById(projectId).orElseThrow(this::notFound);
    }

    private RuntimeException notFound() {
        return denied(HttpStatus.NOT_FOUND, "PROJECT_NOT_FOUND");
    }
}
