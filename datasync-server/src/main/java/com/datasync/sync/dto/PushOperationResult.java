package com.datasync.sync.dto;

import com.datasync.sync.enums.PushResultStatus;
import com.datasync.sync.enums.SyncErrorCode;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.UUID;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record PushOperationResult(UUID operationId, PushResultStatus status, Long resultVersion,
        Long currentVersion, SyncErrorCode errorCode, boolean retryable) {
    public static PushOperationResult applied(UUID id, long version) {
        return new PushOperationResult(id, PushResultStatus.APPLIED, version, null, null, false);
    }

    public static PushOperationResult rejected(UUID id, SyncErrorCode code) {
        return new PushOperationResult(id, PushResultStatus.REJECTED, null, null, code, false);
    }

    public static PushOperationResult conflict(UUID id, SyncErrorCode code) {
        return new PushOperationResult(id, PushResultStatus.CONFLICT, null, null, code, false);
    }

    public static PushOperationResult failed(UUID id) {
        return new PushOperationResult(id, PushResultStatus.FAILED, null, null, SyncErrorCode.INTERNAL_ERROR, true);
    }

    public PushOperationResult withCurrentVersion(Long version) {
        return new PushOperationResult(operationId, status, resultVersion, version, errorCode, retryable);
    }
}
