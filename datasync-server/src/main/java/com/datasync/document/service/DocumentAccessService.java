package com.datasync.document.service;

import com.datasync.collection.service.CollectionAccessService;
import com.datasync.document.entity.Document;
import com.datasync.document.exception.DocumentNotFoundException;
import com.datasync.document.repository.DocumentRepository;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY)
public class DocumentAccessService {
    private final CollectionAccessService collections;
    private final DocumentRepository documents;

    public Document requireActiveOwnedDocument(UUID projectId, UUID collectionId, UUID documentId) {
        collections.requireOwnedCollection(projectId, collectionId);
        return documents.findByIdAndCollection_IdAndCollection_Project_IdAndDeletedFalse(
                        documentId, collectionId, projectId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Document not found"));
    }

    public Document requireOwnedDocumentIncludingDeleted(UUID projectId, UUID collectionId, UUID documentId) {
        collections.requireOwnedCollection(projectId, collectionId);
        return documents.findByIdAndCollection_IdAndCollection_Project_Id(documentId, collectionId, projectId)
                .orElseThrow(DocumentNotFoundException::new);
    }
}
