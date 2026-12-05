CREATE TABLE projects (
    id UUID CONSTRAINT pk_projects PRIMARY KEY,
    name VARCHAR(100) NOT NULL,
    description VARCHAR(500),
    owner_id UUID NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT fk_projects_owner FOREIGN KEY (owner_id) REFERENCES users(id),
    CONSTRAINT ck_projects_name CHECK (btrim(name) <> '')
);

CREATE INDEX idx_projects_owner ON projects (owner_id);
