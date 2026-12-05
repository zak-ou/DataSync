CREATE TABLE sync_operations (
    id UUID CONSTRAINT pk_sync_operations PRIMARY KEY,
    project_id UUID NOT NULL,
    device_id UUID NOT NULL,
    collection_id UUID NOT NULL,
    document_id UUID NOT NULL,
    type VARCHAR(16) NOT NULL,
    payload JSONB,
    base_version BIGINT,
    result_version BIGINT,
    status VARCHAR(16) NOT NULL DEFAULT 'PENDING',
    error_code VARCHAR(64),
    processed_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT fk_sync_operations_project FOREIGN KEY (project_id) REFERENCES projects(id),
    CONSTRAINT fk_sync_operations_device_project FOREIGN KEY (device_id, project_id) REFERENCES devices(id, project_id),
    CONSTRAINT fk_sync_operations_collection_project FOREIGN KEY (collection_id, project_id) REFERENCES collections(id, project_id),
    CONSTRAINT ck_sync_operations_type CHECK (type IN ('CREATE', 'UPDATE', 'DELETE')),
    CONSTRAINT ck_sync_operations_status CHECK (status IN ('PENDING', 'APPLIED', 'CONFLICT', 'REJECTED')),
    CONSTRAINT ck_sync_operations_base_version CHECK (base_version >= 0 AND (type = 'CREATE' OR base_version IS NOT NULL)),
    CONSTRAINT ck_sync_operations_result_version CHECK (result_version >= 0 AND ((status = 'APPLIED') = (result_version IS NOT NULL))),
    CONSTRAINT ck_sync_operations_processed CHECK ((status = 'PENDING') = (processed_at IS NULL)),
    CONSTRAINT ck_sync_operations_payload CHECK (jsonb_typeof(payload) = 'object' AND (type = 'DELETE' OR payload IS NOT NULL))
);

CREATE INDEX idx_sync_operations_project_status ON sync_operations (project_id, status);

CREATE INDEX idx_sync_operations_device ON sync_operations (device_id);

CREATE INDEX idx_sync_operations_collection ON sync_operations (collection_id);
