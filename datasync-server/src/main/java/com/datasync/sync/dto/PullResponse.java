package com.datasync.sync.dto;

import java.util.List;
import java.util.UUID;

public record PullResponse(UUID projectId, long cursor, long nextCursor, boolean hasMore, int count,
        List<ChangeResponse> changes) {}
