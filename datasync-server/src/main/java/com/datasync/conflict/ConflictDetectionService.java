package com.datasync.conflict;

import com.datasync.document.entity.Document;
import com.datasync.sync.dto.PushOperationRequest;
import com.datasync.sync.enums.OperationType;
import com.datasync.sync.enums.SyncErrorCode;
import org.springframework.stereotype.Component;

@Component
public class ConflictDetectionService {
    public Detection classify(PushOperationRequest request, Document document) {
        if (request.baseVersion() != null && request.baseVersion() > document.getVersion()) {
            return new Detection(null, SyncErrorCode.INVALID_BASE_VERSION);
        }
        if (request.type() == OperationType.DELETE && document.isDeleted()) {
            return new Detection(null, SyncErrorCode.DOCUMENT_DELETED);
        }
        return new Detection(switch (request.type()) {
            case CREATE -> ConflictType.CREATE_CREATE;
            case UPDATE -> document.isDeleted() ? ConflictType.UPDATE_DELETE : ConflictType.UPDATE_UPDATE;
            case DELETE -> ConflictType.DELETE_UPDATE;
        }, null);
    }

    public record Detection(ConflictType type, SyncErrorCode rejection) {}
}
