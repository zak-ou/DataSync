package com.datasync.document.service;

import com.datasync.collection.service.CollectionAccessService;
import com.datasync.common.response.PageResponse;
import com.datasync.document.dto.DocumentResponse;
import com.datasync.document.mapper.DocumentMapper;
import com.datasync.document.repository.DocumentRepository;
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
@Transactional(readOnly = true)
public class DocumentQueryService {
    private static final Sort DOCUMENT_ORDER = Sort.by(Sort.Direction.DESC, "createdAt", "id");
    private final CollectionAccessService collections;
    private final DocumentAccessService access;
    private final DocumentRepository documents;

    public PageResponse<DocumentResponse> getDocuments(UUID projectId, UUID collectionId, int page, int size) {
        if (page < 0 || size < 1 || size > 50 || (long) page * size > Integer.MAX_VALUE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid document pagination");
        }
        collections.requireCollection(projectId, collectionId, DOCUMENT_READ);
        return PageResponse.from(documents.findAllByCollection_IdAndCollection_Project_IdAndDeletedFalse(
                collectionId, projectId, PageRequest.of(page, size, DOCUMENT_ORDER)).map(DocumentMapper::toResponse));
    }

    public DocumentResponse getDocument(UUID projectId, UUID collectionId, UUID documentId) {
        return DocumentMapper.toResponse(access.requireActiveOwnedDocument(projectId, collectionId, documentId));
    }
}
