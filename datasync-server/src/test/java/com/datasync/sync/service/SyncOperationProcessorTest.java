package com.datasync.sync.service;

import com.datasync.document.service.DocumentMutationService;
import com.datasync.sync.dto.PushOperationRequest;
import com.datasync.sync.enums.OperationType;
import com.datasync.sync.enums.PushResultStatus;
import com.datasync.sync.enums.SyncErrorCode;
import com.datasync.sync.idempotency.OperationFingerprintService;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class SyncOperationProcessorTest {
    private final DocumentMutationService documents = mock(DocumentMutationService.class);
    private final SyncOperationRecordingService recording = mock(SyncOperationRecordingService.class);
    private final PlatformTransactionManager transactions = mock(PlatformTransactionManager.class);
    private final OperationFingerprintService fingerprints = mock(OperationFingerprintService.class);
    private final SyncOperationProcessor processor = new SyncOperationProcessor(documents, recording, transactions,
            fingerprints, mock(com.datasync.sync.changelog.ChangeLogService.class),
            mock(com.datasync.conflict.ConflictResolutionService.class));

    @Test
    void stopsTheBatchOnAStorageConnectionFailure() {
        when(transactions.getTransaction(any())).thenThrow(new CannotCreateTransactionException("DB unavailable"));
        assertThatThrownBy(() -> processor.process(UUID.randomUUID(), UUID.randomUUID(), operation(), () -> true))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        failure -> assertThat(failure.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));
        verifyNoInteractions(documents, recording);
    }

    @Test
    void rollsBackUnexpectedFailureAndReturnsRetryableFailure() {
        var transaction = new SimpleTransactionStatus();
        when(transactions.getTransaction(any())).thenReturn(transaction);
        when(recording.reserveOrReplay(any(), any(), any(), any())).thenThrow(new IllegalStateException("Recording failed"));
        var result = processor.process(UUID.randomUUID(), UUID.randomUUID(), operation(), () -> true);
        assertThat(result.status()).isEqualTo(PushResultStatus.FAILED);
        assertThat(result.errorCode()).isEqualTo(SyncErrorCode.INTERNAL_ERROR);
        assertThat(result.retryable()).isTrue();
        verify(transactions).rollback(transaction);
        verify(transactions, never()).commit(any());
        verifyNoInteractions(documents);
    }

    private PushOperationRequest operation() {
        return new PushOperationRequest(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                OperationType.DELETE, 0L, null);
    }
}
