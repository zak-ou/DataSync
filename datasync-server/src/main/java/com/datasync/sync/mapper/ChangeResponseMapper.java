package com.datasync.sync.mapper;

import com.datasync.sync.dto.ChangeResponse;
import com.datasync.sync.entity.ChangeLog;
import com.datasync.sync.enums.OperationType;

public final class ChangeResponseMapper {
    private ChangeResponseMapper() {}

    public static ChangeResponse toResponse(ChangeLog change) {
        return new ChangeResponse(change.getCursor(), change.getCollection().getId(), change.getDocumentId(),
                change.getOperationType(), change.getVersion(),
                change.getOperationType() == OperationType.DELETE ? null : change.getSnapshot(), change.getCreatedAt());
    }
}
