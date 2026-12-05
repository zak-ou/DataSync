CREATE TABLE documents (
    id UUID CONSTRAINT pk_documents PRIMARY KEY,
    collection_id UUID NOT NULL,
    data JSONB NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    deleted BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT fk_documents_collection FOREIGN KEY (collection_id) REFERENCES collections(id),
    CONSTRAINT ck_documents_version CHECK (version >= 0),
    CONSTRAINT ck_documents_data_object CHECK (jsonb_typeof(data) = 'object')
);

CREATE INDEX idx_documents_collection ON documents (collection_id);
