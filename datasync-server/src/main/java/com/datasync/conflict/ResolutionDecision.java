package com.datasync.conflict;

public enum ResolutionDecision {
    KEEP_SERVER, APPLY_CLIENT, APPLY_MERGED, APPLY_DELETE, REQUIRE_MANUAL
}
