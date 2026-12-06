package com.datasync.sync.service;

import com.datasync.sync.config.SyncProperties;
import com.datasync.sync.dto.PushOperationResult;
import com.datasync.sync.dto.PushRequest;
import com.datasync.sync.dto.PushResponse;
import com.datasync.sync.validation.PushOperationValidator;
import com.datasync.sync.validation.PushOperationValidator.InvalidOperation;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
@Slf4j
public class PushSynchronizationService {
    private final SyncProperties limits;
    private final PushOperationValidator validator;
    private final SyncOperationRecordingService recording;
    private final SyncOperationProcessor processor;

    public PushResponse push(UUID projectId, PushRequest request) {
        if (request.deviceId() == null || request.operations() == null || request.operations().isEmpty()
                || request.operations().size() > limits.maxBatchSize()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid Push envelope");
        }
        UUID device = request.deviceId();
        try {
            recording.authorizeBatch(projectId, device);
        } catch (RuntimeException failure) {
            SyncOperationProcessor.failIfUnavailable(failure);
            throw failure;
        }

        var results = new ArrayList<PushOperationResult>(request.operations().size());
        var seenDocuments = new HashSet<UUID>();
        for (var entry : request.operations()) {
            long started = System.nanoTime();
            try {
                var operation = validator.validate(entry);
                var result = seenDocuments.add(operation.documentId())
                        ? processor.process(projectId, device, operation)
                        : processor.rejectRepeatedDocument(projectId, device, operation);
                results.add(result);
                log.debug("Push project={} device={} operation={} document={} type={} status={} error={} elapsedMs={}",
                        projectId, device, operation.operationId(), operation.documentId(), operation.type(),
                        result.status(), result.errorCode(), (System.nanoTime() - started) / 1_000_000);
            } catch (InvalidOperation failure) {
                results.add(PushOperationResult.rejected(failure.operationId(), failure.code()));
            }
        }

        try {
            recording.markExchange(projectId, device, Instant.now());
        } catch (RuntimeException failure) {
            log.warn("Push exchange timestamp could not be recorded for project={} device={} failure={}",
                    projectId, device, failure.getClass().getSimpleName());
        }
        return PushResponse.from(results);
    }
}
