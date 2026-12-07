-- Quiesce application writers before running this migration.
LOCK TABLE projects, documents, change_log IN SHARE ROW EXCLUSIVE MODE;

CREATE TABLE project_sync_state (
    project_id UUID CONSTRAINT pk_project_sync_state PRIMARY KEY,
    last_cursor BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT fk_project_sync_state_project FOREIGN KEY (project_id) REFERENCES projects(id),
    CONSTRAINT ck_project_sync_state_cursor CHECK (last_cursor >= 0)
);

INSERT INTO project_sync_state (project_id, last_cursor)
SELECT p.id, coalesce(max(c.cursor), 0)
FROM projects p LEFT JOIN change_log c ON c.project_id = p.id GROUP BY p.id;

CREATE FUNCTION initialize_project_sync_state() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    INSERT INTO project_sync_state (project_id) VALUES (NEW.id);
    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_initialize_project_sync_state
AFTER INSERT ON projects FOR EACH ROW EXECUTE FUNCTION initialize_project_sync_state();

ALTER TABLE change_log ADD COLUMN bootstrap BOOLEAN NOT NULL DEFAULT false;

WITH baseline AS (
    SELECT d.*, c.project_id,
        s.last_cursor + row_number() OVER (PARTITION BY c.project_id ORDER BY c.id, d.id) AS cursor
    FROM documents d
    JOIN collections c ON c.id = d.collection_id
    JOIN project_sync_state s ON s.project_id = c.project_id
)
INSERT INTO change_log (id, cursor, project_id, collection_id, document_id, operation_type, snapshot, version, created_at, bootstrap)
SELECT gen_random_uuid(), cursor, project_id, collection_id, id,
    CASE WHEN deleted THEN 'DELETE' ELSE 'CREATE' END,
    CASE WHEN deleted THEN NULL ELSE data END, version, transaction_timestamp(), true
FROM baseline;

UPDATE project_sync_state s SET last_cursor = latest.cursor
FROM (SELECT project_id, max(cursor) AS cursor FROM change_log GROUP BY project_id) latest
WHERE latest.project_id = s.project_id;
