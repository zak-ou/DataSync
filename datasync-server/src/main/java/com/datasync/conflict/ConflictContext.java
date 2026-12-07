package com.datasync.conflict;

import com.datasync.sync.enums.OperationType;
import com.fasterxml.jackson.databind.JsonNode;

public record ConflictContext(ConflictType type, OperationType operation, JsonNode base, JsonNode server,
        JsonNode client, boolean serverDeleted) {}
