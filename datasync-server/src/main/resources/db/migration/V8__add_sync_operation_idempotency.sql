ALTER TABLE sync_operations
    ADD COLUMN request_fingerprint VARCHAR(64),
    ADD COLUMN fingerprint_version INTEGER,
    ADD COLUMN current_version BIGINT,
    ADD CONSTRAINT ck_sync_operations_fingerprint
        CHECK (
            (request_fingerprint IS NULL AND fingerprint_version IS NULL)
            OR (request_fingerprint IS NOT NULL AND fingerprint_version IS NOT NULL
                AND request_fingerprint ~ '^[0-9a-f]{64}$' AND fingerprint_version > 0)
        ),
    ADD CONSTRAINT ck_sync_operations_current_version
        CHECK (current_version IS NULL OR (
            current_version >= 0 AND request_fingerprint IS NOT NULL AND status = 'CONFLICT'
            AND error_code IS NOT NULL AND error_code IN ('VERSION_MISMATCH', 'CONCURRENT_MODIFICATION')
        ));
