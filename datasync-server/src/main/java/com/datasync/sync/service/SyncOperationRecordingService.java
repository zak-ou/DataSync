package com.datasync.sync.service;

import com.datasync.collection.entity.SyncCollection;
import com.datasync.collection.service.CollectionAccessService;
import com.datasync.device.entity.Device;
import com.datasync.device.repository.DeviceRepository;
import com.datasync.document.repository.DocumentRepository;
import com.datasync.observability.metrics.AfterCommit;
import com.datasync.observability.metrics.IdempotencyMetrics;
import com.datasync.project.service.ProjectAccessService;
import com.datasync.sync.dto.PushOperationRequest;
import com.datasync.sync.dto.PushOperationResult;
import com.datasync.sync.entity.SyncOperation;
import com.datasync.sync.enums.OperationStatus;
import com.datasync.sync.idempotency.IdempotencyProperties;
import com.datasync.sync.idempotency.IdempotencyService;
import com.datasync.sync.idempotency.OperationFingerprintService;
import com.datasync.sync.repository.SyncOperationRepository;
import jakarta.persistence.EntityManager;
import java.sql.SQLException;
import java.time.Instant;
import java.util.UUID;
import static com.datasync.security.authorization.Permission.*;
import lombok.RequiredArgsConstructor;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
public class SyncOperationRecordingService {
    private final ProjectAccessService projects;
    private final CollectionAccessService collections;
    private final DeviceRepository devices;
    private final SyncOperationRepository operations;
    private final DocumentRepository documents;
    private final IdempotencyService idempotency;
    private final IdempotencyProperties properties;
    private final EntityManager entities;
    private final IdempotencyMetrics idempotencyMetrics;

    @Transactional(readOnly = true)
    public void authorizeBatch(UUID projectId, UUID deviceId) {
        projects.requireSyncDevice(projectId, deviceId, SYNC_PUSH);
        if (!devices.existsByIdAndProjectId(deviceId, projectId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Device not found");
        }
    }

    Reservation reserveOrReplay(UUID projectId, UUID deviceId, PushOperationRequest request, String fingerprint) {
        var measurement = idempotencyMetrics.startClaim();
        try {
            Scope scope = authorizeOperation(projectId, deviceId, request);
            var stored = operations.findByIdAndProjectIdAndDeviceId(request.operationId(), projectId, deviceId);
            if (stored.isPresent()) {
                return new Reservation(null, idempotency.replay(request, fingerprint, stored.get()));
            }
            String originalTimeout = (String) entities.createNativeQuery("show lock_timeout").getSingleResult();
            setLockTimeout(properties.lockTimeoutMs() + "ms");
            try {
                var operation = operations.saveAndFlush(new SyncOperation(request.operationId(), scope.device(),
                        scope.collection(), request.documentId(), request.type(), request.data(), request.baseVersion(),
                        fingerprint, OperationFingerprintService.VERSION));
                setLockTimeout(originalTimeout);
                AfterCommit.run(idempotencyMetrics::newOperation);
                return new Reservation(operation, null);
            } catch (DataIntegrityViolationException ex) {
                for (Throwable cause = ex; cause != null; cause = cause.getCause()) {
                    if (cause instanceof ConstraintViolationException violation
                            && "23505".equals(violation.getSQLState())
                            && "pk_sync_operations".equals(violation.getConstraintName())) {
                        throw new DuplicateOperation();
                    }
                }
                throw ex;
            } catch (RuntimeException ex) {
                for (Throwable cause = ex; cause != null; cause = cause.getCause()) {
                    if (cause instanceof SQLException sql && "55P03".equals(sql.getSQLState())) {
                        throw new ReservationTimeout();
                    }
                }
                throw ex;
            }
        } finally {
            idempotencyMetrics.finishClaim(measurement);
        }
    }

    private void setLockTimeout(String timeout) {
        entities.createNativeQuery("select set_config('lock_timeout', :timeout, true)")
                .setParameter("timeout", timeout).getSingleResult();
    }

    PushOperationResult replayAfterCollision(UUID projectId, UUID deviceId, PushOperationRequest request,
            String fingerprint) {
        authorizeOperation(projectId, deviceId, request);
        return operations.findByIdAndProjectIdAndDeviceId(request.operationId(), projectId, deviceId)
                .map(stored -> idempotency.replay(request, fingerprint, stored))
                .orElseGet(() -> idempotency.keyReused(request));
    }

    private Scope authorizeOperation(UUID projectId, UUID deviceId, PushOperationRequest request) {
        projects.requireSyncDevice(projectId, deviceId, SYNC_PUSH);
        var collection = collections.requireCollection(projectId, request.collectionId(), SYNC_PUSH);
        var device = devices.findByIdAndProjectId(deviceId, projectId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Device not found"));
        return new Scope(device, collection);
    }

    void markApplied(SyncOperation operation, long version) {
        operation.complete(OperationStatus.APPLIED, version, null, Instant.now());
        operations.flush();
    }

    PushOperationResult recordUnapplied(UUID projectId, PushOperationRequest request, SyncOperation operation,
            PushOperationResult result, boolean readVersion) {
        Long version = readVersion ? documents.findByIdAndCollection_IdAndCollection_Project_Id(
                request.documentId(), request.collectionId(), projectId).map(document -> document.getVersion()).orElse(null)
                : null;
        operation.complete(OperationStatus.valueOf(result.status().name()), null, version,
                result.errorCode().name(), Instant.now());
        operations.flush();
        return result.withCurrentVersion(version);
    }

    @Transactional
    public void markExchange(UUID projectId, UUID deviceId, Instant at) {
        devices.recordPushExchange(projectId, deviceId, at);
    }

    static final class DuplicateOperation extends RuntimeException {}
    static final class ReservationTimeout extends RuntimeException {}

    record Reservation(SyncOperation operation, PushOperationResult replay) {}
    private record Scope(Device device, SyncCollection collection) {}
}
