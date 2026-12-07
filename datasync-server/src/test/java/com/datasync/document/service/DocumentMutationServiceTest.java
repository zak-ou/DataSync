package com.datasync.document.service;

import com.datasync.document.entity.Document;
import java.util.UUID;
import static com.datasync.security.authorization.Permission.*;
import org.junit.jupiter.api.Test;
import com.datasync.collection.service.CollectionAccessService;
import com.datasync.document.exception.*;
import com.datasync.document.repository.DocumentRepository;
import com.datasync.document.validation.DocumentDataValidator;
import jakarta.persistence.EntityManager;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@org.junit.jupiter.api.extension.ExtendWith(org.mockito.junit.jupiter.MockitoExtension.class)
class DocumentMutationServiceTest {
    private final UUID project = UUID.randomUUID();
    private final UUID collection = UUID.randomUUID();
    private final UUID id = UUID.randomUUID();
    private final com.fasterxml.jackson.databind.node.ObjectNode data =
            com.fasterxml.jackson.databind.node.JsonNodeFactory.instance.objectNode().put("stock", 5);
    private final com.datasync.collection.entity.SyncCollection parent =
            new com.datasync.collection.entity.SyncCollection("products", null);
    private final Document document = new Document(id, parent, data);

    @Mock CollectionAccessService collections;
    @Mock DocumentAccessService access;
    @Mock DocumentRepository documents;
    @Mock DocumentDataValidator validator;
    @Mock EntityManager entities;
    @InjectMocks DocumentMutationService service;

    @Test
    void createsWithDefensiveCopyAndPreservesClientId() {
        when(collections.requireCollection(project, collection, SYNC_PUSH)).thenReturn(parent);
        when(documents.saveAndFlush(any(Document.class))).thenAnswer(call -> call.getArgument(0));
        var created = service.create(project, collection, id, data);
        data.put("stock", 99);
        assertThat(created.getId()).isEqualTo(id);
        assertThat(created.getCollection()).isSameAs(parent);
        assertThat(created.getData().path("stock").intValue()).isEqualTo(5);
    }

    @Test
    void rejectsMissingIdentifierAndInvalidBaseVersion() {
        assertThatThrownBy(() -> service.create(project, collection, null, data))
                .isInstanceOf(InvalidDocumentException.class);
        assertThatThrownBy(() -> service.softDelete(project, collection, id, -1L))
                .isInstanceOf(InvalidDocumentException.class);
        verifyNoInteractions(documents, access);
    }

    @Test
    void rejectsStaleAndDeletedDocuments() {
        when(access.requireSyncDocumentIncludingDeleted(project, collection, id)).thenReturn(document);
        ReflectionTestUtils.setField(document, "version", 1L);
        assertThatThrownBy(() -> service.replace(project, collection, id, 0L, data))
                .isInstanceOf(DocumentVersionMismatchException.class);
        document.setDeleted(true);
        assertThatThrownBy(() -> service.replace(project, collection, id, 1L, data))
                .isInstanceOf(DocumentDeletedException.class);
        verifyNoInteractions(documents);
    }

    @Test
    void replacesDataAndSoftDeletesInTheSameCollection() {
        ReflectionTestUtils.setField(document, "version", 0L);
        when(access.requireSyncDocumentIncludingDeleted(project, collection, id)).thenReturn(document);
        var replacement = data.objectNode().put("title", "New");
        service.replace(project, collection, id, 0L, replacement);
        var deleted = service.softDelete(project, collection, id, 0L);
        assertThat(deleted.getData()).isEqualTo(replacement).isNotSameAs(replacement);
        assertThat(deleted.getCollection()).isSameAs(parent);
        assertThat(deleted.isDeleted()).isTrue();
        verify(documents, times(2)).flush();
    }
}
