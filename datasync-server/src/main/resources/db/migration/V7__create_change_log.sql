CREATE TABLE change_log (
    id UUID CONSTRAINT pk_change_log PRIMARY KEY,
    cursor BIGINT NOT NULL,
    project_id UUID NOT NULL,
    collection_id UUID NOT NULL,
    document_id UUID NOT NULL,
    operation_type VARCHAR(16) NOT NULL,
    snapshot JSONB,
    version BIGINT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT fk_change_log_project FOREIGN KEY (project_id) REFERENCES projects(id),
    CONSTRAINT fk_change_log_collection_project FOREIGN KEY (collection_id, project_id) REFERENCES collections(id, project_id),
    CONSTRAINT uk_change_log_project_cursor UNIQUE (project_id, cursor),
    CONSTRAINT ck_change_log_cursor CHECK (cursor > 0),
    CONSTRAINT ck_change_log_version CHECK (version >= 0),
    CONSTRAINT ck_change_log_operation_type CHECK (operation_type IN ('CREATE', 'UPDATE', 'DELETE')),
    CONSTRAINT ck_change_log_snapshot CHECK (jsonb_typeof(snapshot) = 'object')
);

CREATE INDEX idx_change_log_collection ON change_log (collection_id);
