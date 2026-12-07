package com.datasync.document.service;

import com.datasync.document.entity.Document;
import java.util.UUID;
import static com.datasync.security.authorization.Permission.*;
import org.junit.jupiter.api.Test;
import com.datasync.collection.service.CollectionAccessService;
import com.datasync.document.repository.DocumentRepository;
import java.util.List;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@org.junit.jupiter.api.extension.ExtendWith(org.mockito.junit.jupiter.MockitoExtension.class)
class DocumentQueryServiceTest {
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
    @InjectMocks DocumentQueryService service;

    @Test
    void mapsOnlyTheAuthorizedPageAndDetail() {
        var page = PageRequest.of(0, 20, Sort.by(Sort.Direction.DESC, "createdAt", "id"));
        when(documents.findAllByCollection_IdAndCollection_Project_IdAndDeletedFalse(collection, project, page))
                .thenReturn(new PageImpl<>(List.of(document), page, 1));
        when(access.requireActiveOwnedDocument(project, collection, id)).thenReturn(document);
        var result = service.getDocuments(project, collection, 0, 20);
        assertThat(result.totalElements()).isOne();
        assertThat(result.content()).containsExactly(service.getDocument(project, collection, id));
        assertThat(result.content().getFirst().id()).isEqualTo(id);
        verify(collections).requireCollection(project, collection, DOCUMENT_READ);
    }

    @Test
    void rejectsOversizePageBeforeReading() {
        assertThatThrownBy(() -> service.getDocuments(project, collection, 0, 51))
                .isInstanceOf(ResponseStatusException.class);
        verifyNoInteractions(documents);
    }
}
