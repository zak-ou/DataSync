CREATE TABLE devices (
    id UUID CONSTRAINT pk_devices PRIMARY KEY,
    name VARCHAR(100) NOT NULL,
    platform VARCHAR(16) NOT NULL,
    project_id UUID NOT NULL,
    registered_by_id UUID NOT NULL,
    last_sync_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT fk_devices_project FOREIGN KEY (project_id) REFERENCES projects(id),
    CONSTRAINT fk_devices_registered_by FOREIGN KEY (registered_by_id) REFERENCES users(id),
    CONSTRAINT uk_devices_id_project UNIQUE (id, project_id),
    CONSTRAINT ck_devices_name CHECK (btrim(name) <> ''),
    CONSTRAINT ck_devices_platform CHECK (platform IN ('ANDROID', 'IOS', 'WEB', 'DESKTOP', 'OTHER'))
);

CREATE INDEX idx_devices_project ON devices (project_id);

CREATE INDEX idx_devices_registered_by ON devices (registered_by_id);
