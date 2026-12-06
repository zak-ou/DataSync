package com.datasync.sync.service;

import com.datasync.collection.service.CollectionAccessService;
import com.datasync.device.repository.DeviceRepository;
import com.datasync.document.repository.DocumentRepository;
import com.datasync.project.service.ProjectAccessService;
import com.datasync.sync.dto.PushOperationRequest;
import com.datasync.sync.dto.PushOperationResult;
import com.datasync.sync.entity.SyncOperation;
import com.datasync.sync.enums.OperationStatus;
import com.datasync.sync.repository.SyncOperationRepository;
import java.time.Instant;
import java.util.UUID;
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

    @Transactional(readOnly = true)
    public void authorizeBatch(UUID projectId, UUID deviceId) {
        projects.requireOwnedProject(projectId);
        if (!devices.existsByIdAndProjectId(deviceId, projectId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Device not found");
        }
    }

    SyncOperation reserve(UUID projectId, UUID deviceId, PushOperationRequest request) {
        var collection = collections.requireOwnedCollection(projectId, request.collectionId());
        var device = devices.findByIdAndProjectId(deviceId, projectId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Device not found"));
        if (operations.existsById(request.operationId())) {
            throw new DuplicateOperation();
        }
        try {
            return operations.saveAndFlush(new SyncOperation(request.operationId(), device, collection,
                    request.documentId(), request.type(), request.data(), request.baseVersion()));
        } catch (DataIntegrityViolationException ex) {
            for (Throwable cause = ex; cause != null; cause = cause.getCause()) {
                if (cause instanceof ConstraintViolationException violation
                        && "23505".equals(violation.getSQLState())
                        && "pk_sync_operations".equals(violation.getConstraintName())) {
                    throw new DuplicateOperation();
                }
            }
            throw ex;
        }
    }

    void markApplied(SyncOperation operation, long version) {
        operation.complete(OperationStatus.APPLIED, version, null, Instant.now());
        operations.flush();
    }

    PushOperationResult recordUnapplied(UUID projectId, UUID deviceId, PushOperationRequest request,
            PushOperationResult result, boolean readVersion) {
        var operation = reserve(projectId, deviceId, request);
        operation.complete(OperationStatus.valueOf(result.status().name()), null, result.errorCode().name(), Instant.now());
        operations.flush();
        if (!readVersion) {
            return result;
        }
        Long version = documents.findByIdAndCollection_IdAndCollection_Project_Id(
                request.documentId(), request.collectionId(), projectId).map(document -> document.getVersion()).orElse(null);
        return result.withCurrentVersion(version);
    }

    @Transactional
    public void markExchange(UUID projectId, UUID deviceId, Instant at) {
        devices.recordPushExchange(projectId, deviceId, at);
    }

    static final class DuplicateOperation extends RuntimeException {}
}
