package com.datasync.collection.service;

import com.datasync.collection.entity.SyncCollection;
import com.datasync.collection.repository.SyncCollectionRepository;
import com.datasync.project.entity.Project;
import com.datasync.project.service.ProjectAccessService;
import com.datasync.user.entity.User;
import java.util.Optional;
import java.util.UUID;
import static com.datasync.security.authorization.Permission.*;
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
class CollectionAccessServiceTest {
    @Mock ProjectAccessService projects;
    @Mock SyncCollectionRepository collections;
    @InjectMocks CollectionAccessService access;

    private final UUID projectId = UUID.randomUUID();
    private final UUID collectionId = UUID.randomUUID();

    @Test
    void returnsTheCollectionFromTheAuthorizedProject() {
        var project = new Project("Inventory", null, new User("Tester", "fixture@example.invalid", "fixture-hash"));
        var collection = new SyncCollection("products", project);
        when(collections.findByIdAndProjectId(collectionId, projectId)).thenReturn(Optional.of(collection));

        assertThat(access.requireCollection(projectId, collectionId, COLLECTION_READ)).isSameAs(collection);
        var order = inOrder(projects, collections);
        order.verify(projects).requireAccessibleProject(projectId, COLLECTION_READ);
        order.verify(collections).findByIdAndProjectId(collectionId, projectId);
    }

    @Test
    void keepsInaccessibleProjectOpaque() {
        var failure = new ResponseStatusException(HttpStatus.NOT_FOUND, "Project not found");
        when(projects.requireAccessibleProject(projectId, COLLECTION_READ)).thenThrow(failure);
        assertThatThrownBy(() -> access.requireCollection(projectId, collectionId, COLLECTION_READ)).isSameAs(failure);
        verifyNoInteractions(collections);
    }

    @Test
    void returnsSameNotFoundForAbsentAndOutOfScopeCollections() {
        UUID outside = UUID.randomUUID();
        for (UUID id : new UUID[] {collectionId, outside}) {
            when(collections.findByIdAndProjectId(id, projectId)).thenReturn(Optional.empty());
            assertThatThrownBy(() -> access.requireCollection(projectId, id, COLLECTION_READ))
                    .isInstanceOfSatisfying(ResponseStatusException.class, failure -> {
                        assertThat(failure.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
                        assertThat(failure.getReason()).isEqualTo("Collection not found");
                    });
        }
    }
}
