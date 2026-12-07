package com.datasync.conflict;

public enum ConflictType {
    UPDATE_UPDATE, UPDATE_DELETE, DELETE_UPDATE, CREATE_CREATE, BASE_SNAPSHOT_UNAVAILABLE
}
