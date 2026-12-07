package com.datasync.project.service;

import com.datasync.project.entity.Project;
import com.datasync.project.repository.ProjectRepository;
import com.datasync.security.authorization.AuthorizationService;
import com.datasync.user.entity.User;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import static com.datasync.security.authorization.Permission.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class ProjectAccessServiceTest {
    private final ProjectRepository projects = mock(ProjectRepository.class);
    private final AuthorizationService authorization = mock(AuthorizationService.class);
    private final ProjectAccessService access = new ProjectAccessService(projects, authorization);
    private final UUID tenant = UUID.randomUUID();
    private final UUID projectId = UUID.randomUUID();
    private final Project project = new Project("Test", null, mock(User.class), tenant);

    @Test
    void derivesTenantFromProjectAndChecksRequestedPermission() {
        when(projects.findById(projectId)).thenReturn(Optional.of(project));
        assertThat(access.requireAccessibleProject(projectId, PROJECT_READ)).isSameAs(project);
        verify(authorization).requireProjectPermission(tenant, projectId, PROJECT_READ);
    }

    @Test
    void rejectsMissingProjectBeforeAuthorization() {
        assertThatThrownBy(() -> access.requireAccessibleProject(projectId, PROJECT_READ))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        exception -> assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
        verifyNoInteractions(authorization);
    }

    @Test
    void verifiesUpdatePermissionBeforeAcquiringWriteLock() {
        when(projects.findById(projectId)).thenReturn(Optional.of(project));
        when(projects.findForUpdate(projectId)).thenReturn(Optional.of(project));
        assertThat(access.lockAccessibleProject(projectId)).isSameAs(project);
        var order = inOrder(authorization, projects);
        order.verify(authorization).requireProjectPermission(tenant, projectId, PROJECT_UPDATE);
        order.verify(projects).findForUpdate(projectId);
        order.verify(authorization).requireProjectPermission(tenant, projectId, PROJECT_UPDATE);
    }
}
