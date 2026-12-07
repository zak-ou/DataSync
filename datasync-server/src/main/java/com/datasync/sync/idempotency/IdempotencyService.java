package com.datasync.sync.idempotency;

import com.datasync.sync.dto.PushOperationRequest;
import com.datasync.sync.dto.PushOperationResult;
import com.datasync.sync.entity.SyncOperation;
import com.datasync.sync.enums.OperationStatus;
import com.datasync.sync.enums.PushResultStatus;
import com.datasync.sync.enums.SyncErrorCode;
import java.util.Objects;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Service;

@Service
@EnableConfigurationProperties(IdempotencyProperties.class)
public class IdempotencyService {
    // The caller must authorize the requested project, device and collection before using a scoped row.
    public PushOperationResult replay(PushOperationRequest request, String fingerprint, SyncOperation stored) {
        if (!stored.getCollection().getId().equals(request.collectionId())) {
            return keyReused(request);
        }
        if (stored.getRequestFingerprint() != null
                && Objects.equals(stored.getFingerprintVersion(), OperationFingerprintService.VERSION)
                && !stored.getRequestFingerprint().equals(fingerprint)) {
            return keyReused(request);
        }
        if (stored.getStatus() == OperationStatus.PENDING) {
            return PushOperationResult.inProgress(request.operationId());
        }
        if (stored.getRequestFingerprint() == null
                || !Objects.equals(stored.getFingerprintVersion(), OperationFingerprintService.VERSION)) {
            return PushOperationResult.rejected(request.operationId(), SyncErrorCode.LEGACY_OPERATION_RESULT_UNAVAILABLE);
        }
        var errorCode = stored.getErrorCode() == null ? null : SyncErrorCode.valueOf(stored.getErrorCode());
        return new PushOperationResult(stored.getId(), PushResultStatus.valueOf(stored.getStatus().name()),
                stored.getResultVersion(), stored.getCurrentVersion(), errorCode, false, true, stored.getConflictResult());
    }

    public PushOperationResult keyReused(PushOperationRequest request) {
        return PushOperationResult.rejected(request.operationId(), SyncErrorCode.IDEMPOTENCY_KEY_REUSED);
    }
}
