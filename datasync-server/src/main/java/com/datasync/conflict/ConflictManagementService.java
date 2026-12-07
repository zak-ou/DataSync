package com.datasync.conflict;

import com.datasync.collection.mapper.SyncCollectionMapper;
import com.datasync.collection.repository.SyncCollectionRepository;
import com.datasync.collection.service.CollectionAccessService;
import com.datasync.common.response.PageResponse;
import com.datasync.document.exception.InvalidDocumentException;
import com.datasync.document.repository.DocumentRepository;
import com.datasync.document.service.DocumentMutationService;
import com.datasync.document.validation.DocumentDataValidator;
import com.datasync.observability.metrics.AfterCommit;
import com.datasync.observability.metrics.ConflictMetrics;
import com.datasync.project.service.ProjectAccessService;
import com.datasync.security.service.CurrentUserService;
import com.datasync.sync.changelog.ChangeLogService;
import com.datasync.sync.enums.OperationType;
import com.datasync.sync.idempotency.CanonicalJsonSerializer;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import java.security.MessageDigest;
import io.micrometer.observation.annotation.Observed;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Objects;
import java.util.UUID;
import static com.datasync.security.authorization.Permission.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
public class ConflictManagementService {
    private final ProjectAccessService projects;
    private final com.datasync.audit.SecurityAuditService audit;
    private final CollectionAccessService collections;
    private final SyncCollectionRepository collectionRows;
    private final CurrentUserService users;
    private final SyncConflictRepository conflicts;
    private final DocumentRepository documents;
    private final DocumentMutationService mutations;
    private final ChangeLogService changes;
    private final DocumentDataValidator validator;
    private final CanonicalJsonSerializer canonical;
    private final ConflictMetrics metrics;

    @Transactional
    public com.datasync.collection.dto.CollectionResponse configure(UUID project, UUID collection, ResolutionStrategy strategy) {
        var entity = collections.requireCollection(project, collection, CONFLICT_CONFIGURE);
        entity.changeConflictResolutionStrategy(strategy);
        collectionRows.flush();
        audit.record(projects.requirePermission(project, CONFLICT_CONFIGURE), "CONFLICT_STRATEGY_CHANGED", "COLLECTION", collection);
        return SyncCollectionMapper.toResponse(entity);
    }

    @Transactional(readOnly = true)
    public PageResponse<ConflictSummary> list(UUID project, ConflictStatus status, UUID collection, UUID document,
            ConflictType type, ResolutionStrategy strategy, int page, int size) {
        if (page < 0 || size < 1 || size > 100 || (long) page * size > Integer.MAX_VALUE) {
            throw error(HttpStatus.BAD_REQUEST, "INVALID_CONFLICT_PAGE", "Invalid conflict pagination");
        }
        projects.requireAccessibleProject(project, CONFLICT_READ);
        var order = Sort.by(Sort.Direction.DESC, "createdAt", "id");
        return PageResponse.from(conflicts.list(project, status, collection, document, type, strategy,
                PageRequest.of(page, size, order)));
    }

    @Transactional(readOnly = true)
    public ConflictResponse get(UUID project, UUID id) {
        projects.requireAccessibleProject(project, CONFLICT_READ);
        return ConflictResponse.of(conflicts.findByIdAndProjectId(id, project).orElseThrow(this::notFound));
    }

    @Observed(name = "datasync.conflict.manual.resolve")
    @Transactional
    public ConflictResponse resolve(UUID project, UUID id, ResolveConflictRequest request) {
        var row = lock(project, id);
        String fingerprint = fingerprint(project, id, request);
        if (request.resolutionId().equals(row.getResolutionId())) {
            if (!fingerprint.equals(row.getResolutionFingerprint())) {
                throw error(HttpStatus.CONFLICT, "RESOLUTION_ID_REUSED", "Resolution ID is already in use");
            }
            return ConflictResponse.of(row);
        }
        if (conflicts.existsByResolutionId(request.resolutionId())) {
            throw error(HttpStatus.CONFLICT, "RESOLUTION_ID_REUSED", "Resolution ID is already in use");
        }
        requirePending(row);
        long started = System.nanoTime();
        boolean custom = request.decision() == ManualResolutionDecision.USE_CUSTOM;
        boolean hasData = request.resolvedData() != null && !request.resolvedData().isNull();
        if (hasData != custom) {
            throw error(HttpStatus.BAD_REQUEST, "INVALID_RESOLUTION_DATA", "Only a custom resolution requires data");
        }
        if (custom) {
            try {
                validator.validate(request.resolvedData());
            } catch (InvalidDocumentException invalid) {
                throw error(HttpStatus.BAD_REQUEST, "INVALID_RESOLUTION_DATA", "Invalid custom document data");
            }
        }
        var document = documents.findLockedByIdAndCollection_Id(row.getDocumentId(), row.getCollectionId())
                .orElseThrow(this::stale);
        if (!Objects.equals(document.getVersion(), request.expectedServerVersion())) {
            var error = stale();
            error.getBody().setProperty("currentServerVersion", document.getVersion());
            error.getBody().setProperty("serverDeleted", document.isDeleted());
            throw error;
        }
        if (request.decision() != ManualResolutionDecision.USE_SERVER) {
            if (document.isDeleted() || request.decision() == ManualResolutionDecision.USE_CLIENT
                    && row.getOperationType() == OperationType.CREATE) {
                throw error(HttpStatus.CONFLICT, "RESOLUTION_NOT_ALLOWED", "Decision is incompatible with the document state");
            }
            long version = document.getVersion();
            boolean delete = request.decision() == ManualResolutionDecision.USE_CLIENT
                    && row.getOperationType() == OperationType.DELETE;
            document = delete
                    ? mutations.softDelete(project, row.getCollectionId(), row.getDocumentId(), version)
                    : mutations.replace(project, row.getCollectionId(), row.getDocumentId(), version,
                            custom ? request.resolvedData() : row.getClientSnapshot());
            changes.appendIfChanged(document, delete ? OperationType.DELETE : OperationType.UPDATE, version,
                    request.resolutionId());
        }
        row.finish(ConflictStatus.MANUALLY_RESOLVED, document, users.requireCurrentUser().getId(),
                request.decision().name(), request.resolutionId(), fingerprint);
        conflicts.flush();
        audit.record(projects.requirePermission(project, CONFLICT_RESOLVE), "CONFLICT_RESOLVED", "CONFLICT", id);
        AfterCommit.run(() -> metrics.resolved(row.getStrategy(), "MANUAL", request.decision().name(),
                Duration.ofNanos(System.nanoTime() - started)));
        return ConflictResponse.of(row);
    }

    @Observed(name = "datasync.conflict.dismiss")
    @Transactional
    public ConflictResponse dismiss(UUID project, UUID id, String reason) {
        var row = lock(project, id);
        if (row.getStatus() != ConflictStatus.DISMISSED) {
            requirePending(row);
            row.finish(ConflictStatus.DISMISSED, null, users.requireCurrentUser().getId(), reason, null, null);
            audit.record(projects.requirePermission(project, CONFLICT_RESOLVE), "CONFLICT_DISMISSED", "CONFLICT", id);
            AfterCommit.run(metrics::dismissed);
        }
        return ConflictResponse.of(row);
    }

    private SyncConflict lock(UUID project, UUID id) {
        projects.requireAccessibleProject(project, CONFLICT_RESOLVE);
        return conflicts.findLockedByIdAndProjectId(id, project).orElseThrow(this::notFound);
    }

    private void requirePending(SyncConflict row) {
        if (row.getStatus() != ConflictStatus.PENDING) {
            throw error(HttpStatus.CONFLICT, "CONFLICT_TERMINAL", "Conflict already has a terminal decision");
        }
    }

    private String fingerprint(UUID project, UUID id, ResolveConflictRequest request) {
        var input = JsonNodeFactory.instance.objectNode().put("version", 1).put("project", project.toString())
                .put("conflict", id.toString()).put("decision", request.decision().name())
                .put("expectedServerVersion", request.expectedServerVersion());
        input.set("resolvedData", request.resolvedData());
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(canonical.serialize(input)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    private ResponseStatusException notFound() {
        return error(HttpStatus.NOT_FOUND, "CONFLICT_NOT_FOUND", "Conflict not found");
    }

    private ResponseStatusException stale() {
        return error(HttpStatus.CONFLICT, "RESOLUTION_STALE", "The current server version differs from the expected version");
    }

    static ResponseStatusException error(HttpStatus status, String code, String detail) {
        var ex = new ResponseStatusException(status, detail);
        ex.getBody().setProperty("errorCode", code);
        return ex;
    }
}
