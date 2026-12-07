package com.datasync.conflict;

import com.datasync.document.repository.DocumentRepository;
import com.datasync.document.service.DocumentMutationService;
import com.datasync.document.exception.InvalidDocumentException;
import com.datasync.document.validation.DocumentDataValidator;
import com.datasync.observability.metrics.AfterCommit;
import com.datasync.observability.metrics.ConflictMetrics;
import com.datasync.sync.changelog.ChangeLogService;
import com.datasync.sync.dto.PushOperationRequest;
import com.datasync.sync.dto.PushOperationResult;
import com.datasync.sync.entity.ChangeLog;
import com.datasync.sync.entity.SyncOperation;
import com.datasync.sync.enums.OperationType;
import com.datasync.sync.enums.SyncErrorCode;
import com.datasync.sync.idempotency.CanonicalJsonSerializer;
import com.datasync.sync.repository.ChangeLogRepository;
import io.micrometer.observation.annotation.Observed;
import java.time.Duration;
import java.util.Arrays;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Slf4j
public class ConflictResolutionService {
    private final DocumentRepository documents;
    private final ChangeLogRepository journal;
    private final SyncConflictRepository conflicts;
    private final ConflictStrategyResolver strategies;
    private final ConflictDetectionService detection;
    private final DocumentMutationService mutations;
    private final DocumentDataValidator validator;
    private final ChangeLogService changes;
    private final CanonicalJsonSerializer canonical;
    private final ConflictMetrics metrics;

    @Observed(name = "datasync.conflict.resolve")
    @Transactional(propagation = Propagation.MANDATORY)
    public PushOperationResult resolve(SyncOperation reserved, PushOperationRequest request, PushOperationResult previous) {
        long started = System.nanoTime();
        var project = reserved.getProject().getId();
        var document = documents.findLockedByIdAndCollection_Id(request.documentId(), request.collectionId()).orElse(null);
        if (document == null) {
            return previous;
        }
        long version = document.getVersion();
        var detected = detection.classify(request, document);
        if (detected.rejection() != null) {
            return PushOperationResult.rejected(request.operationId(), detected.rejection());
        }
        ConflictType type = detected.type();
        var selected = reserved.getCollection().getConflictResolutionStrategy();
        var base = findBase(reserved, request);
        if (type == ConflictType.UPDATE_UPDATE && selected == ResolutionStrategy.FIELD_LEVEL_MERGE
                && (base == null || base.getSnapshot() == null || base.getOperationType() == OperationType.DELETE)) {
            type = ConflictType.BASE_SNAPSHOT_UNAVAILABLE;
        }
        var context = new ConflictContext(type, request.type(), base == null ? null : base.getSnapshot(),
                document.isDeleted() ? null : document.getData().deepCopy(),
                request.data() == null ? null : request.data().deepCopy(), document.isDeleted());
        var result = strategies.resolve(selected, context);
        if (result.decision() == ResolutionDecision.APPLY_MERGED) {
            try {
                validator.validate(result.snapshot());
            } catch (InvalidDocumentException invalid) {
                result = ConflictResolutionResult.decision(ResolutionDecision.REQUIRE_MANUAL, null, "MERGED_PAYLOAD_INVALID");
            }
        }
        var history = new SyncConflict(reserved, request, document, type, selected, base, result);
        PushOperationResult outcome = PushOperationResult.conflict(request.operationId(),
                type == ConflictType.BASE_SNAPSHOT_UNAVAILABLE ? SyncErrorCode.BASE_SNAPSHOT_UNAVAILABLE : previous.errorCode());
        if (result.decision() == ResolutionDecision.APPLY_CLIENT || result.decision() == ResolutionDecision.APPLY_MERGED) {
            var updated = mutations.replace(project, request.collectionId(), document.getId(), version, result.snapshot());
            changes.appendIfChanged(updated, OperationType.UPDATE, version, request.operationId());
            history.finish(ConflictStatus.AUTO_RESOLVED, updated, null, result.reason(), null, null);
            outcome = PushOperationResult.applied(request.operationId(), updated.getVersion());
        } else if (result.decision() == ResolutionDecision.KEEP_SERVER) {
            history.finish(ConflictStatus.AUTO_RESOLVED, document, null, result.reason(), null, null);
        }
        conflicts.saveAndFlush(history);
        var metricType = type;
        var metricHistory = history;
        var decision = result.decision();
        AfterCommit.run(() -> {
            metrics.detected(metricType, selected);
            if (metricHistory.getStatus() == ConflictStatus.AUTO_RESOLVED) {
                metrics.resolved(selected, "AUTOMATIC", decision.name(),
                        Duration.ofNanos(System.nanoTime() - started));
            }
        });
        log.debug("Conflict staged project={} collection={} document={} operation={} conflict={} type={} strategy={} status={} decision={}",
                project, request.collectionId(), request.documentId(), request.operationId(), history.getId(),
                type, selected, history.getStatus(), result.decision());
        return outcome.withConflict(new ConflictPushResult(history.getId(), request.baseVersion(), version,
                new ConflictPushResult.Resolution(selected, history.getStatus(), result.decision())));
    }

    private ChangeLog findBase(SyncOperation reserved, PushOperationRequest request) {
        if (request.baseVersion() == null) {
            return null;
        }
        var matches = journal.findByProjectIdAndCollection_IdAndDocumentIdAndVersionOrderByCursorDesc(
                reserved.getProject().getId(), request.collectionId(), request.documentId(), request.baseVersion());
        if (matches.isEmpty()) {
            return null;
        }
        var latest = matches.getFirst();
        var snapshot = latest.getSnapshot();
        boolean deleted = latest.getOperationType() == OperationType.DELETE;
        for (var entry : matches) {
            var other = entry.getSnapshot();
            if ((entry.getOperationType() == OperationType.DELETE) != deleted
                    || !(Objects.equals(snapshot, other) || snapshot != null && other != null
                    && Arrays.equals(canonical.serialize(snapshot), canonical.serialize(other)))) {
                return null;
            }
        }
        return latest;
    }
}
