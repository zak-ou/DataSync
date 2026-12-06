package com.datasync.document.mapper;

import com.datasync.document.dto.DocumentResponse;
import com.datasync.document.entity.Document;

public final class DocumentMapper {
    private DocumentMapper() {}

    public static DocumentResponse toResponse(Document document) {
        return new DocumentResponse(document.getId(), document.getCollection().getId(),
                document.getData().deepCopy(), document.getVersion(), document.isDeleted(),
                document.getCreatedAt(), document.getUpdatedAt());
    }
}
