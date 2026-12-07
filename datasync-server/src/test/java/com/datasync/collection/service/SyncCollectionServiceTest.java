package com.datasync.collection.service;

import com.datasync.collection.dto.CreateCollectionRequest;
import com.datasync.collection.entity.SyncCollection;
import com.datasync.collection.repository.SyncCollectionRepository;
import com.datasync.project.entity.Project;
import com.datasync.project.service.ProjectAccessService;
import com.datasync.user.entity.User;
import jakarta.persistence.EntityManager;
import jakarta.validation.Validation;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;
import static com.datasync.security.authorization.Permission.*;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SyncCollectionServiceTest {
    @Mock SyncCollectionRepository collections;
    @Mock ProjectAccessService projects;
    @Mock CollectionAccessService access;
    @Mock EntityManager entities;
    @InjectMocks SyncCollectionService service;

    private final UUID projectId = UUID.randomUUID();
    private final UUID collectionId = UUID.randomUUID();
    private final Project project = new Project("Inventory", null,
            new User("Owner", "owner@example.invalid", "fixture-hash"));
    private final CreateCollectionRequest request = new CreateCollectionRequest("products");

    @BeforeEach
    void assignProjectId() {
        ReflectionTestUtils.setField(project, "id", projectId);
    }

    @Test
    void createsAndMapsACollectionWithTheAuthorizedProject() {
        when(projects.requireAccessibleProject(projectId, COLLECTION_MANAGE)).thenReturn(project);
        when(collections.saveAndFlush(any(SyncCollection.class))).thenAnswer(call -> {
            SyncCollection saved = call.getArgument(0);
            assertThat(saved.getProject()).isSameAs(project);
            ReflectionTestUtils.setField(saved, "id", collectionId);
            return saved;
        });

        var result = service.createCollection(projectId, request);
        assertThat(result.id()).isEqualTo(collectionId);
        assertThat(result.projectId()).isEqualTo(projectId);
        assertThat(result.name()).isEqualTo("products");
    }

    @Test
    void returnsConflictBeforeWritingIfNameExists() {
        when(collections.existsByProjectIdAndName(projectId, "products")).thenReturn(true);
        assertThatThrownBy(() -> service.createCollection(projectId, request)).satisfies(this::assertConflict);
        verify(collections, never()).saveAndFlush(any(SyncCollection.class));
    }

    @Test
    void translatesOnlyTheExpectedDatabaseConstraint() {
        var duplicate = violation("23505", "uk_collection_project_name");
        var otherUniqueViolation = violation("23505", "pk_collections");
        var otherSqlState = violation("23503", "uk_collection_project_name");
        when(collections.saveAndFlush(any(SyncCollection.class)))
                .thenThrow(duplicate, otherUniqueViolation, otherSqlState);

        assertThatThrownBy(() -> service.createCollection(projectId, request)).satisfies(this::assertConflict);
        assertThatThrownBy(() -> service.createCollection(projectId, request)).isSameAs(otherUniqueViolation);
        assertThatThrownBy(() -> service.createCollection(projectId, request)).isSameAs(otherSqlState);
        verifyNoInteractions(entities);
    }

    @Test
    void stopsBeforeTouchingRepositoryForAnInaccessibleProject() {
        var missing = new ResponseStatusException(HttpStatus.NOT_FOUND, "Project not found");
        when(projects.requireAccessibleProject(eq(projectId), any())).thenThrow(missing);
        assertThatThrownBy(() -> service.createCollection(projectId, request)).isSameAs(missing);
        assertThatThrownBy(() -> service.getCollections(projectId, 0, 20)).isSameAs(missing);
        verifyNoInteractions(collections);
    }

    @Test
    void mapsTheScopedPageAndDetail() {
        var page = PageRequest.of(0, 20, Sort.by(Sort.Direction.DESC, "createdAt", "id"));
        var collection = new SyncCollection("products", project);
        ReflectionTestUtils.setField(collection, "id", collectionId);
        when(collections.findAllByProjectId(projectId, page)).thenReturn(new PageImpl<>(List.of(collection)));
        when(access.requireCollection(projectId, collectionId, COLLECTION_READ)).thenReturn(collection);

        var result = service.getCollections(projectId, 0, 20);
        assertThat(result.totalElements()).isOne();
        assertThat(result.content()).containsExactly(service.getCollection(projectId, collectionId));
    }

    @Test
    void validatesTechnicalNameWithoutNormalizingIt() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var validator = factory.getValidator();
            assertThat(validator.validate(new CreateCollectionRequest("products_v2"))).isEmpty();
            for (String invalid : List.of("Products", " products", "products ", "123products", "a".repeat(101))) {
                assertThat(validator.validate(new CreateCollectionRequest(invalid))).hasSize(1);
            }
        }
    }

    private DataIntegrityViolationException violation(String state, String constraint) {
        return new DataIntegrityViolationException("Test failure",
                new ConstraintViolationException("Test constraint", new SQLException("Test failure", state), constraint));
    }

    private void assertConflict(Throwable error) {
        assertThat(error).isInstanceOfSatisfying(ResponseStatusException.class, failure -> {
            assertThat(failure.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
            assertThat(failure.getReason()).isEqualTo("A collection with this name already exists in the project");
        });
    }
}
