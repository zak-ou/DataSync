package com.datasync.collection.service;

import com.datasync.collection.entity.SyncCollection;
import com.datasync.collection.repository.SyncCollectionRepository;
import com.datasync.project.service.ProjectAccessService;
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
public class CollectionAccessService {
    private final ProjectAccessService projects;
    private final SyncCollectionRepository collections;

    public SyncCollection requireOwnedCollection(UUID projectId, UUID collectionId) {
        projects.requireOwnedProject(projectId);
        return collections.findByIdAndProjectId(collectionId, projectId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Collection not found"));
    }
}
