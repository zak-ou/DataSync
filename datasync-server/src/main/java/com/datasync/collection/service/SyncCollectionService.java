package com.datasync.collection.service;

import com.datasync.collection.dto.CollectionResponse;
import com.datasync.collection.dto.CreateCollectionRequest;
import com.datasync.collection.entity.SyncCollection;
import com.datasync.collection.mapper.SyncCollectionMapper;
import com.datasync.collection.repository.SyncCollectionRepository;
import com.datasync.common.response.PageResponse;
import com.datasync.project.service.ProjectAccessService;
import jakarta.persistence.EntityManager;
import java.util.UUID;
import static com.datasync.security.authorization.Permission.*;
import lombok.RequiredArgsConstructor;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class SyncCollectionService {
    private static final Sort COLLECTION_ORDER = Sort.by(Sort.Direction.DESC, "createdAt", "id");
    private static final String UNIQUE_NAME_CONSTRAINT = "uk_collection_project_name";

    private final SyncCollectionRepository collections;
    private final ProjectAccessService projects;
    private final CollectionAccessService access;
    private final EntityManager entities;

    @Transactional
    public CollectionResponse createCollection(UUID projectId, CreateCollectionRequest request) {
        var project = projects.requireAccessibleProject(projectId, COLLECTION_MANAGE);
        if (collections.existsByProjectIdAndName(projectId, request.name())) {
            throw duplicateName();
        }

        SyncCollection collection;
        try {
            collection = collections.saveAndFlush(new SyncCollection(request.name(), project));
        } catch (DataIntegrityViolationException ex) {
            for (Throwable cause = ex; cause != null; cause = cause.getCause()) {
                if (cause instanceof ConstraintViolationException violation
                        && "23505".equals(violation.getSQLState())
                        && UNIQUE_NAME_CONSTRAINT.equals(violation.getConstraintName())) {
                    throw duplicateName();
                }
            }
            throw ex;
        }
        entities.refresh(collection);
        return SyncCollectionMapper.toResponse(collection);
    }

    public PageResponse<CollectionResponse> getCollections(UUID projectId, int page, int size) {
        if (page < 0 || size < 1 || size > 100 || (long) page * size > Integer.MAX_VALUE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid collection pagination");
        }
        projects.requireAccessibleProject(projectId, COLLECTION_READ);
        return PageResponse.from(collections.findAllByProjectId(projectId, PageRequest.of(page, size, COLLECTION_ORDER))
                .map(SyncCollectionMapper::toResponse));
    }

    public CollectionResponse getCollection(UUID projectId, UUID collectionId) {
        return SyncCollectionMapper.toResponse(access.requireCollection(projectId, collectionId, COLLECTION_READ));
    }

    private ResponseStatusException duplicateName() {
        return new ResponseStatusException(HttpStatus.CONFLICT, "A collection with this name already exists in the project");
    }
}
