package com.datasync.sync.dto;

import java.util.List;

public record PushResponse(int totalOperations, int appliedOperations, int conflictOperations,
        int rejectedOperations, int failedOperations, List<PushOperationResult> results) {
    public static PushResponse from(List<PushOperationResult> results) {
        int applied = 0, conflicts = 0, rejected = 0, failed = 0;
        for (var result : results) {
            switch (result.status()) {
                case APPLIED -> applied++;
                case CONFLICT -> conflicts++;
                case REJECTED -> rejected++;
                case FAILED -> failed++;
            }
        }
        return new PushResponse(results.size(), applied, conflicts, rejected, failed, List.copyOf(results));
    }
}
