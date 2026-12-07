package com.datasync.sync.idempotency;

import com.datasync.collection.entity.SyncCollection;
import com.datasync.observability.metrics.IdempotencyMetrics;
import com.datasync.sync.dto.PushOperationRequest;
import com.datasync.sync.entity.SyncOperation;
import com.datasync.sync.enums.OperationStatus;
import com.datasync.sync.enums.OperationType;
import com.datasync.sync.enums.PushResultStatus;
import com.datasync.sync.enums.SyncErrorCode;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.UUID;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class IdempotencyServiceTest {
    private final IdempotencyService idempotency = new IdempotencyService(
            new IdempotencyMetrics(new SimpleMeterRegistry()));

    @Test
    void readsOnlyStoredResultAndRejectsChangedContent() {
        var request = new PushOperationRequest(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                OperationType.UPDATE, 2L, null);
        var stored = mock(SyncOperation.class);
        var collection = mock(SyncCollection.class);
        when(collection.getId()).thenReturn(request.collectionId());
        when(stored.getCollection()).thenReturn(collection);
        when(stored.getId()).thenReturn(request.operationId());
        when(stored.getRequestFingerprint()).thenReturn("hash");
        when(stored.getFingerprintVersion()).thenReturn(OperationFingerprintService.VERSION);
        when(stored.getStatus()).thenReturn(OperationStatus.CONFLICT);
        when(stored.getErrorCode()).thenReturn("VERSION_MISMATCH");
        when(stored.getCurrentVersion()).thenReturn(3L);

        var replay = idempotency.replay(request, "hash", stored);
        assertThat(replay.status()).isEqualTo(PushResultStatus.CONFLICT);
        assertThat(replay.currentVersion()).isEqualTo(3L);
        assertThat(replay.replayed()).isTrue();
        assertThat(replay.retryable()).isFalse();
        assertThat(idempotency.replay(request, "different", stored).errorCode())
                .isEqualTo(SyncErrorCode.IDEMPOTENCY_KEY_REUSED);

        when(stored.getStatus()).thenReturn(OperationStatus.PENDING);
        assertThat(idempotency.replay(request, "hash", stored).retryable()).isTrue();
        when(stored.getStatus()).thenReturn(OperationStatus.CONFLICT);
        when(stored.getRequestFingerprint()).thenReturn(null);
        assertThat(idempotency.replay(request, "hash", stored).errorCode())
                .isEqualTo(SyncErrorCode.LEGACY_OPERATION_RESULT_UNAVAILABLE);
    }
}
