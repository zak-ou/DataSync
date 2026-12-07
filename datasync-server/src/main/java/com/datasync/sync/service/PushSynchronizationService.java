package com.datasync.sync.service;

import com.datasync.observability.metrics.PushMetrics;
import com.datasync.sync.config.SyncProperties;
import com.datasync.sync.dto.PushOperationResult;
import com.datasync.sync.dto.PushRequest;
import com.datasync.sync.dto.PushResponse;
import com.datasync.sync.validation.PushOperationValidator;
import com.datasync.sync.validation.PushOperationValidator.InvalidOperation;
import io.micrometer.observation.annotation.Observed;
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
    private final PushMetrics metrics;

    public PushResponse push(UUID projectId, PushRequest request) {
        return push(projectId, request, -1);
    }

    @Observed(name = "datasync.sync.push")
    public PushResponse push(UUID projectId, PushRequest request, long requestBytes) {
        var measurement = metrics.start();
        long requestStarted = System.nanoTime();
        int processed = 0;
        try {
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
                    var result = processor.process(projectId, device, operation,
                            () -> seenDocuments.add(operation.documentId()));
                    results.add(result);
                    processed++;
                    metrics.operation(operation.type().name(), result.status(), result.replayed());
                    log.debug("Push project={} device={} operation={} document={} type={} status={} replayed={} error={} elapsedMs={}",
                            projectId, device, operation.operationId(), operation.documentId(), operation.type(),
                            result.status(), result.replayed(), result.errorCode(),
                            (System.nanoTime() - started) / 1_000_000);
                } catch (InvalidOperation failure) {
                    results.add(PushOperationResult.rejected(failure.operationId(), failure.code()));
                    processed++;
                    metrics.operation("UNKNOWN", com.datasync.sync.enums.PushResultStatus.REJECTED, false);
                }
            }

            try {
                recording.markExchange(projectId, device, Instant.now());
            } catch (RuntimeException failure) {
                log.warn("Push exchange timestamp could not be recorded for project={} device={} failure={}",
                        projectId, device, failure.getClass().getSimpleName());
            }
            var response = PushResponse.from(results);
            log.info("event=sync.push.completed operations={} applied={} conflicts={} rejected={} failed={} replayed={} elapsedMs={}",
                    response.totalOperations(), response.appliedOperations(), response.conflictOperations(),
                    response.rejectedOperations(), response.failedOperations(), response.replayedOperations(),
                    (System.nanoTime() - requestStarted) / 1_000_000);
            return response;
        } finally {
            metrics.finish(measurement, processed, requestBytes);
        }
    }
}
