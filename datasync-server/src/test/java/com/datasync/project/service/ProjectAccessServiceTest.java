package com.datasync.project.service;

import com.datasync.project.entity.Project;
import com.datasync.project.repository.ProjectRepository;
import com.datasync.security.service.CurrentUserService;
import com.datasync.user.entity.User;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ProjectAccessServiceTest {
    @Mock User owner;
    @Mock ProjectRepository projects;
    @Mock CurrentUserService currentUser;
    @InjectMocks ProjectAccessService access;

    private final UUID projectId = UUID.randomUUID();
    private final UUID ownerId = UUID.randomUUID();

    @BeforeEach
    void authenticate() {
        when(currentUser.requireCurrentUser()).thenReturn(owner);
        when(owner.getId()).thenReturn(ownerId);
    }

    @Test
    void usesCurrentIdentityForReadAndLock() {
        var project = new Project("Owned", null, owner);
        when(projects.findByIdAndOwnerId(projectId, ownerId)).thenReturn(Optional.of(project));
        when(projects.findOwnedForUpdate(projectId, ownerId)).thenReturn(Optional.of(project));
        assertThat(access.requireOwnedProject(projectId)).isSameAs(project);
        assertThat(access.lockOwnedProject(projectId)).isSameAs(project);
    }

    @Test
    void hidesMissingAndInaccessibleProjects() {
        when(projects.findByIdAndOwnerId(projectId, ownerId)).thenReturn(Optional.empty());
        when(projects.findOwnedForUpdate(projectId, ownerId)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> access.requireOwnedProject(projectId)).satisfies(this::assertNotFound);
        assertThatThrownBy(() -> access.lockOwnedProject(projectId)).satisfies(this::assertNotFound);
    }

    private void assertNotFound(Throwable error) {
        assertThat(error).isInstanceOfSatisfying(ResponseStatusException.class, failure -> {
            assertThat(failure.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
            assertThat(failure.getReason()).isEqualTo("Project not found");
        });
    }
}
