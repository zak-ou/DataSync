package com.datasync.document.service;

import com.datasync.collection.service.CollectionAccessService;
import com.datasync.document.entity.Document;
import com.datasync.document.exception.DocumentAlreadyExistsException;
import com.datasync.document.exception.DocumentDeletedException;
import com.datasync.document.exception.DocumentVersionMismatchException;
import com.datasync.document.exception.InvalidDocumentException;
import com.datasync.document.exception.InvalidDocumentException.Reason;
import com.datasync.document.repository.DocumentRepository;
import com.datasync.document.validation.DocumentDataValidator;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import java.util.Objects;
import java.util.UUID;
import static com.datasync.security.authorization.Permission.*;
import lombok.RequiredArgsConstructor;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
public class DocumentMutationService {
    private final CollectionAccessService collections;
    private final DocumentAccessService access;
    private final DocumentRepository documents;
    private final DocumentDataValidator validator;
    private final EntityManager entities;

    public Document create(UUID projectId, UUID collectionId, UUID documentId, JsonNode data) {
        requireIdentifiers(projectId, collectionId, documentId);
        var collection = collections.requireCollection(projectId, collectionId, SYNC_PUSH);
        validator.validate(data);
        if (documents.existsById(documentId)) {
            throw new DocumentAlreadyExistsException();
        }
        try {
            // A null boxed version marks this client-assigned UUID as new in Spring Data JPA.
            return documents.saveAndFlush(new Document(documentId, collection, data.deepCopy()));
        } catch (DataIntegrityViolationException ex) {
            for (Throwable cause = ex; cause != null; cause = cause.getCause()) {
                if (cause instanceof ConstraintViolationException violation
                        && "23505".equals(violation.getSQLState())
                        && "pk_documents".equals(violation.getConstraintName())) {
                    throw new DocumentAlreadyExistsException();
                }
            }
            throw ex;
        }
    }

    public Document replace(UUID projectId, UUID collectionId, UUID documentId, Long baseVersion, JsonNode data) {
        Document document = requireMutableDocument(projectId, collectionId, documentId, baseVersion);
        validator.validate(data);
        if (document.getData().equals(DocumentMutationService::compareValues, data)) {
            entities.lock(document, LockModeType.OPTIMISTIC);
            return document;
        }
        document.setData(data.deepCopy());
        return flush(document);
    }

    public Document softDelete(UUID projectId, UUID collectionId, UUID documentId, Long baseVersion) {
        Document document = requireMutableDocument(projectId, collectionId, documentId, baseVersion);
        document.setDeleted(true);
        return flush(document);
    }

    private Document requireMutableDocument(UUID projectId, UUID collectionId, UUID documentId, Long baseVersion) {
        requireIdentifiers(projectId, collectionId, documentId);
        if (baseVersion == null || baseVersion < 0) {
            throw new InvalidDocumentException(Reason.BASE_VERSION, "A nonnegative base version is required");
        }
        Document document = access.requireSyncDocumentIncludingDeleted(projectId, collectionId, documentId);
        if (document.isDeleted()) {
            throw new DocumentDeletedException();
        }
        if (!Objects.equals(document.getVersion(), baseVersion)) {
            throw new DocumentVersionMismatchException();
        }
        return document;
    }

    private Document flush(Document document) {
        try {
            documents.flush();
            return document;
        } catch (OptimisticLockingFailureException ex) {
            throw new DocumentVersionMismatchException(ex);
        }
    }

    private void requireIdentifiers(UUID projectId, UUID collectionId, UUID documentId) {
        if (projectId == null || collectionId == null || documentId == null) {
            throw new InvalidDocumentException(Reason.IDENTIFIER, "Project, collection and document identifiers are required");
        }
    }

    private static int compareValues(JsonNode left, JsonNode right) {
        if (left.isNumber() && right.isNumber()) {
            return left.decimalValue().compareTo(right.decimalValue());
        }
        return left.equals(right) ? 0 : 1;
    }
}
