package com.datasync.conflict;

public enum ResolutionStrategy {
    SERVER_WINS, CLIENT_WINS, LAST_WRITE_WINS, FIELD_LEVEL_MERGE, MANUAL
}
