CREATE TABLE collections (
    id UUID CONSTRAINT pk_collections PRIMARY KEY,
    name VARCHAR(100) NOT NULL,
    project_id UUID NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT fk_collections_project FOREIGN KEY (project_id) REFERENCES projects(id),
    CONSTRAINT uk_collection_project_name UNIQUE (project_id, name),
    CONSTRAINT uk_collections_id_project UNIQUE (id, project_id),
    CONSTRAINT ck_collections_name CHECK (btrim(name) <> '')
);
