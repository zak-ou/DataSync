package com.datasync.document.mapper;

import com.datasync.document.entity.Document;
import java.util.UUID;
import org.junit.jupiter.api.Test;


import static org.assertj.core.api.Assertions.*;

class DocumentMapperTest {
    private final UUID project = UUID.randomUUID();
    private final UUID collection = UUID.randomUUID();
    private final UUID id = UUID.randomUUID();
    private final com.fasterxml.jackson.databind.node.ObjectNode data =
            com.fasterxml.jackson.databind.node.JsonNodeFactory.instance.objectNode().put("stock", 5);
    private final com.datasync.collection.entity.SyncCollection parent =
            new com.datasync.collection.entity.SyncCollection("products", null);
    private final Document document = new Document(id, parent, data);

    @Test
    void copiesJsonOutOfTheEntity() {
        var response = DocumentMapper.toResponse(document);
        data.put("stock", 9);
        assertThat(response.id()).isEqualTo(id);
        assertThat(response.data().path("stock").intValue()).isEqualTo(5);
    }
}
