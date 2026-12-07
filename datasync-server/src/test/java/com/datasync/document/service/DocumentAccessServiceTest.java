package com.datasync.document.service;

import com.datasync.document.entity.Document;
import java.util.UUID;
import static com.datasync.security.authorization.Permission.*;
import org.junit.jupiter.api.Test;
import com.datasync.collection.service.CollectionAccessService;
import com.datasync.document.exception.DocumentNotFoundException;
import com.datasync.document.repository.DocumentRepository;
import java.util.Optional;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@org.junit.jupiter.api.extension.ExtendWith(org.mockito.junit.jupiter.MockitoExtension.class)
class DocumentAccessServiceTest {
    private final UUID project = UUID.randomUUID();
    private final UUID collection = UUID.randomUUID();
    private final UUID id = UUID.randomUUID();
    private final com.fasterxml.jackson.databind.node.ObjectNode data =
            com.fasterxml.jackson.databind.node.JsonNodeFactory.instance.objectNode().put("stock", 5);
    private final com.datasync.collection.entity.SyncCollection parent =
            new com.datasync.collection.entity.SyncCollection("products", null);
    private final Document document = new Document(id, parent, data);

    @Mock CollectionAccessService collections;
    @Mock DocumentRepository documents;
    @InjectMocks DocumentAccessService access;

    @Test
    void readsACollectionScopedDocumentAfterAuthorizingItsCollection() {
        when(documents.findByIdAndCollection_IdAndCollection_Project_IdAndDeletedFalse(id, collection, project))
                .thenReturn(Optional.of(document));
        assertThat(access.requireActiveOwnedDocument(project, collection, id)).isSameAs(document);
        var order = inOrder(collections, documents);
        order.verify(collections).requireCollection(project, collection, DOCUMENT_READ);
        order.verify(documents).findByIdAndCollection_IdAndCollection_Project_IdAndDeletedFalse(id, collection, project);
    }

    @Test
    void keepsMissingRecordsOpaque() {
        assertThatThrownBy(() -> access.requireActiveOwnedDocument(project, collection, id))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        failure -> assertThat(failure.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
        assertThatThrownBy(() -> access.requireSyncDocumentIncludingDeleted(project, collection, id))
                .isInstanceOf(DocumentNotFoundException.class);
    }
}
