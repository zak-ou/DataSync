package com.datasync.project.service;

import com.datasync.project.dto.CreateProjectRequest;
import com.datasync.project.dto.UpdateProjectRequest;
import com.datasync.project.entity.Project;
import com.datasync.project.repository.ProjectRepository;
import com.datasync.security.service.CurrentUserService;
import com.datasync.user.entity.User;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.UUID;
import static com.datasync.security.authorization.Permission.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ProjectServiceTest {
    @Mock ProjectRepository projects;
    @Mock ProjectAccessService access;
    @Mock CurrentUserService currentUser;
    @Mock EntityManager entities;
    @Mock com.datasync.security.authorization.AuthorizationService authorization;
    @Mock User owner;
    @InjectMocks ProjectService service;

    private final UUID ownerId = UUID.randomUUID();
    private final UUID projectId = UUID.randomUUID();
    private Project existing;

    @BeforeEach
    void prepare() {
        existing = new Project("Original", "Offline", owner);
    }

    @Test
    void createsNormalizedProjectWithCurrentOwnerAndOptionalDescription() {
        when(currentUser.requireCurrentUser()).thenReturn(owner);
        when(owner.getId()).thenReturn(ownerId);
        when(projects.saveAndFlush(any(Project.class))).thenAnswer(call -> {
            Project project = call.getArgument(0);
            assertThat(project.getOwner()).isSameAs(owner);
            return project;
        });
        var result = service.createProject(UUID.randomUUID(), new CreateProjectRequest("  Inventory  ", null));
        assertThat(result.name()).isEqualTo("Inventory");
        assertThat(result.description()).isNull();
        assertThat(result.ownerId()).isEqualTo(ownerId);
    }

    @Test
    void rejectsCreationWhenIdentityIsMissing() {
        when(currentUser.requireCurrentUser())
                .thenThrow(new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        assertThatThrownBy(() -> service.createProject(new CreateProjectRequest("Inventory", null)))
                .isInstanceOf(ResponseStatusException.class);
        verifyNoInteractions(projects);
    }

    @Test
    void returnsScopedPageMetadataAndMappedContent() {
        var page = PageRequest.of(0, 20);
        when(currentUser.requireCurrentUser()).thenReturn(owner);
        when(owner.getId()).thenReturn(ownerId);
        when(projects.findVisibleProjects(ownerId, page)).thenReturn(new PageImpl<>(List.of(existing), page, 1));
        var result = service.getMyProjects(0, 20);
        assertThat(result.totalElements()).isOne();
        assertThat(result.content().getFirst().name()).isEqualTo("Original");
        assertThat(result.hasNext()).isFalse();
    }

    @Test
    void mapsAuthorizedProject() {
        when(access.requireAccessibleProject(projectId, PROJECT_READ)).thenReturn(existing);
        assertThat(service.getProject(projectId).name()).isEqualTo("Original");
    }

    @Test
    void appliesPatchWithoutReplacingOmittedValues() throws Exception {
        when(access.lockAccessibleProject(projectId)).thenReturn(existing);
        var jackson = new ObjectMapper();
        var rename = jackson.readValue("{\"name\":\" Renamed \"}", UpdateProjectRequest.class);
        assertThat(service.updateProject(projectId, rename).description()).isEqualTo("Offline");
        var clear = jackson.readValue("{\"description\":null}", UpdateProjectRequest.class);
        var updated = service.updateProject(projectId, clear);
        assertThat(updated.name()).isEqualTo("Renamed");
        assertThat(updated.description()).isNull();
    }

    @Test
    void rejectsEmptyPatchBeforeLocking() {
        assertThatThrownBy(() -> service.updateProject(projectId, new UpdateProjectRequest()))
                .isInstanceOf(ResponseStatusException.class);
        verifyNoInteractions(access);
    }
}
