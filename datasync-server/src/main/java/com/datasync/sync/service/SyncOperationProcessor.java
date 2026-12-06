package com.datasync.sync.service;

import com.datasync.document.exception.DocumentAlreadyExistsException;
import com.datasync.document.exception.DocumentDeletedException;
import com.datasync.document.exception.DocumentNotFoundException;
import com.datasync.document.exception.DocumentVersionMismatchException;
import com.datasync.document.exception.InvalidDocumentException;
import com.datasync.document.service.DocumentMutationService;
import com.datasync.sync.dto.PushOperationRequest;
import com.datasync.sync.dto.PushOperationResult;
import com.datasync.sync.enums.SyncErrorCode;
import com.datasync.sync.service.SyncOperationRecordingService.DuplicateOperation;
import jakarta.persistence.OptimisticLockException;
import java.sql.SQLException;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.hibernate.StaleStateException;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

@Service
@Slf4j
public class SyncOperationProcessor {
    private final DocumentMutationService documents;
    private final SyncOperationRecordingService recording;
    private final TransactionTemplate transaction;

    public SyncOperationProcessor(DocumentMutationService documents, SyncOperationRecordingService recording,
            PlatformTransactionManager transactions) {
        this.documents = documents;
        this.recording = recording;
        transaction = new TransactionTemplate(transactions);
        transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    public PushOperationResult process(UUID projectId, UUID deviceId, PushOperationRequest operation) {
        try {
            return transaction.execute(status -> {
                var reservation = recording.reserve(projectId, deviceId, operation);
                var document = switch (operation.type()) {
                    case CREATE -> documents.create(projectId, operation.collectionId(), operation.documentId(),
                            operation.data());
                    case UPDATE -> documents.replace(projectId, operation.collectionId(), operation.documentId(),
                            operation.baseVersion(), operation.data());
                    case DELETE -> documents.softDelete(projectId, operation.collectionId(), operation.documentId(),
                            operation.baseVersion());
                };
                recording.markApplied(reservation, document.getVersion());
                return PushOperationResult.applied(operation.operationId(), document.getVersion());
            });
        } catch (RuntimeException failure) {
            PushOperationResult result = classify(operation.operationId(), failure);
            return switch (result.errorCode()) {
                case DUPLICATE_OPERATION, COLLECTION_NOT_FOUND, INTERNAL_ERROR -> result;
                default -> recordUnapplied(projectId, deviceId, operation, result,
                        result.errorCode() == SyncErrorCode.VERSION_MISMATCH
                                || result.errorCode() == SyncErrorCode.CONCURRENT_MODIFICATION);
            };
        }
    }

    public PushOperationResult rejectRepeatedDocument(UUID projectId, UUID deviceId, PushOperationRequest operation) {
        return recordUnapplied(projectId, deviceId, operation,
                PushOperationResult.rejected(operation.operationId(), SyncErrorCode.REPEATED_DOCUMENT), false);
    }

    private PushOperationResult recordUnapplied(UUID projectId, UUID deviceId, PushOperationRequest operation,
            PushOperationResult result, boolean readVersion) {
        try {
            return transaction.execute(status -> recording.recordUnapplied(projectId, deviceId, operation, result, readVersion));
        } catch (RuntimeException failure) {
            return classify(operation.operationId(), failure);
        }
    }

    private PushOperationResult classify(UUID id, RuntimeException failure) {
        failIfUnavailable(failure);
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
            switch (cause) {
                case DuplicateOperation ignored -> {
                    return PushOperationResult.rejected(id, SyncErrorCode.DUPLICATE_OPERATION);
                }
                case DocumentAlreadyExistsException ignored -> {
                    return PushOperationResult.conflict(id, SyncErrorCode.DOCUMENT_ALREADY_EXISTS);
                }
                case DocumentVersionMismatchException mismatch -> {
                    return PushOperationResult.conflict(id, mismatch.getCause() == null
                            ? SyncErrorCode.VERSION_MISMATCH : SyncErrorCode.CONCURRENT_MODIFICATION);
                }
                case OptimisticLockingFailureException ignored -> {
                    return PushOperationResult.conflict(id, SyncErrorCode.CONCURRENT_MODIFICATION);
                }
                case OptimisticLockException ignored -> {
                    return PushOperationResult.conflict(id, SyncErrorCode.CONCURRENT_MODIFICATION);
                }
                case StaleStateException ignored -> {
                    return PushOperationResult.conflict(id, SyncErrorCode.CONCURRENT_MODIFICATION);
                }
                case DocumentNotFoundException ignored -> {
                    return PushOperationResult.rejected(id, SyncErrorCode.DOCUMENT_NOT_FOUND);
                }
                case DocumentDeletedException ignored -> {
                    return PushOperationResult.rejected(id, SyncErrorCode.DOCUMENT_DELETED);
                }
                case InvalidDocumentException ignored -> {
                    return PushOperationResult.rejected(id, SyncErrorCode.INVALID_PAYLOAD);
                }
                case ResponseStatusException response when response.getStatusCode().value() == 404 -> {
                    return PushOperationResult.rejected(id, SyncErrorCode.COLLECTION_NOT_FOUND);
                }
                default -> { }
            }
        }
        log.warn("Push operation {} rolled back after {}", id, failure.getClass().getSimpleName());
        return PushOperationResult.failed(id);
    }

    static void failIfUnavailable(RuntimeException failure) {
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
            if (cause instanceof CannotCreateTransactionException || cause instanceof DataAccessResourceFailureException
                    || cause instanceof SQLException sql && sql.getSQLState() != null && sql.getSQLState().startsWith("08")) {
                throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Push storage is temporarily unavailable");
            }
        }
    }
}
