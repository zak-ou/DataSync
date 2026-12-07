package com.datasync.sync.dto;

import java.util.UUID;

public record PullRequest(UUID deviceId, long cursor, int limit) {
    public static final int DEFAULT_LIMIT = 100;
    public static final int MAX_LIMIT = 500;

    public PullRequest {
        if (deviceId == null || cursor < 0 || limit < 1 || limit > MAX_LIMIT) {
            throw new IllegalArgumentException("Invalid Pull request");
        }
    }
}
