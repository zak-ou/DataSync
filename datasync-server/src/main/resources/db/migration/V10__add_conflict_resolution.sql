ALTER TABLE collections ADD COLUMN conflict_resolution_strategy VARCHAR(30) NOT NULL DEFAULT 'MANUAL',
    ADD CONSTRAINT ck_collection_conflict_strategy CHECK (conflict_resolution_strategy IN
        ('SERVER_WINS','CLIENT_WINS','LAST_WRITE_WINS','FIELD_LEVEL_MERGE','MANUAL'));

ALTER TABLE sync_operations ADD COLUMN conflict_result JSONB,
    ADD CONSTRAINT uk_sync_operations_conflict_scope UNIQUE (id, project_id, collection_id, device_id);

CREATE TABLE sync_conflicts (
    id UUID PRIMARY KEY,
    project_id UUID NOT NULL,
    collection_id UUID NOT NULL,
    device_id UUID NOT NULL,
    operation_id UUID NOT NULL UNIQUE,
    document_id UUID NOT NULL,
    conflict_type VARCHAR(32) NOT NULL CHECK (conflict_type IN
        ('UPDATE_UPDATE','UPDATE_DELETE','DELETE_UPDATE','CREATE_CREATE','BASE_SNAPSHOT_UNAVAILABLE')),
    operation_type VARCHAR(16) NOT NULL CHECK (operation_type IN ('CREATE','UPDATE','DELETE')),
    strategy VARCHAR(30) NOT NULL CHECK (strategy IN ('SERVER_WINS','CLIENT_WINS','LAST_WRITE_WINS','FIELD_LEVEL_MERGE','MANUAL')),
    status VARCHAR(24) NOT NULL CHECK (status IN ('PENDING','AUTO_RESOLVED','MANUALLY_RESOLVED','DISMISSED')),
    base_version BIGINT CHECK (base_version >= 0),
    server_version BIGINT NOT NULL CHECK (server_version >= 0),
    server_deleted BOOLEAN NOT NULL,
    base_deleted BOOLEAN,
    base_snapshot JSONB CHECK (jsonb_typeof(base_snapshot) = 'object'),
    server_snapshot JSONB CHECK (jsonb_typeof(server_snapshot) = 'object'),
    client_snapshot JSONB CHECK (jsonb_typeof(client_snapshot) = 'object'),
    conflicting_fields JSONB NOT NULL CHECK (jsonb_typeof(conflicting_fields) = 'array'),
    resolved_snapshot JSONB CHECK (jsonb_typeof(resolved_snapshot) = 'object'),
    resolved_version BIGINT CHECK (resolved_version >= 0),
    resolution_reason VARCHAR(240),
    resolved_by UUID REFERENCES users(id),
    created_at TIMESTAMPTZ NOT NULL,
    resolved_at TIMESTAMPTZ,
    resolution_id UUID CONSTRAINT uk_sync_conflicts_resolution_id UNIQUE,
    resolution_fingerprint VARCHAR(64),
    CONSTRAINT fk_conflict_scope FOREIGN KEY (operation_id, project_id, collection_id, device_id)
        REFERENCES sync_operations(id, project_id, collection_id, device_id),
    CONSTRAINT ck_conflict_resolution CHECK ((status = 'PENDING') = (resolved_at IS NULL)
        AND (status = 'MANUALLY_RESOLVED') = (resolution_id IS NOT NULL)
        AND (resolution_id IS NULL) = (resolution_fingerprint IS NULL)
        AND (resolution_fingerprint IS NULL OR resolution_fingerprint ~ '^[0-9a-f]{64}$')
        AND (status IN ('MANUALLY_RESOLVED','DISMISSED')) = (resolved_by IS NOT NULL))
);
CREATE INDEX idx_conflicts_project_status_date ON sync_conflicts(project_id, status, created_at DESC, id DESC);
CREATE INDEX idx_conflicts_project_created ON sync_conflicts(project_id, created_at DESC, id DESC);
CREATE INDEX idx_conflicts_project_collection_status ON sync_conflicts(project_id, collection_id, status);
CREATE INDEX idx_conflicts_project_document ON sync_conflicts(project_id, document_id);
