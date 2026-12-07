package com.datasync.collection.mapper;

import com.datasync.collection.dto.CollectionResponse;
import com.datasync.collection.entity.SyncCollection;

public final class SyncCollectionMapper {
    private SyncCollectionMapper() {}

    public static CollectionResponse toResponse(SyncCollection collection) {
        return new CollectionResponse(collection.getId(), collection.getProject().getId(), collection.getName(),
                collection.getCreatedAt(), collection.getUpdatedAt(), collection.getConflictResolutionStrategy());
    }
}
