\set ON_ERROR_STOP on
BEGIN;
DO $guard$
BEGIN
    IF NOT starts_with(current_database(), 'datasync_schema_test_') THEN
        RAISE EXCEPTION 'Use a dedicated datasync_schema_test_ database';
    END IF;
END
$guard$;

-- Each exception block is a subtransaction. Require the exact failing constraint.
CREATE FUNCTION pg_temp.expect_violation(statement text, expected text) RETURNS void
LANGUAGE plpgsql AS $$
DECLARE
    actual text;
BEGIN
    BEGIN
        EXECUTE statement;
    EXCEPTION WHEN integrity_constraint_violation THEN
        GET STACKED DIAGNOSTICS actual = CONSTRAINT_NAME;
        IF actual = expected THEN
            RETURN;
        END IF;
        RAISE EXCEPTION 'Expected %, got % for %', expected, actual, statement;
    END;
    RAISE EXCEPTION 'Expected violation of % for %', expected, statement;
END
$$;

DO $tests$
DECLARE
    owner_uuid uuid := gen_random_uuid();
    project_a uuid := gen_random_uuid();
    project_b uuid := gen_random_uuid();
    device_a uuid := gen_random_uuid();
    collection_a uuid := gen_random_uuid();
    collection_b uuid := gen_random_uuid();
    doc uuid := gen_random_uuid();
    operation uuid := gen_random_uuid();
    change_id uuid := gen_random_uuid();
    required_table text;
BEGIN
    FOREACH required_table IN ARRAY ARRAY['users','projects','devices','collections','documents','sync_operations','change_log'] LOOP
        IF to_regclass('public.' || required_table) IS NULL THEN
            RAISE EXCEPTION 'Missing table %', required_table;
        END IF;
    END LOOP;

    INSERT INTO users (id,name,email,password_hash,created_at,updated_at)
    VALUES (owner_uuid,'Schema test','schema@example.invalid','test-hash',now(),now());
    INSERT INTO projects (id,name,owner_id,created_at,updated_at)
    VALUES (project_a,'A',owner_uuid,now(),now()), (project_b,'B',owner_uuid,now(),now());
    INSERT INTO collections (id,name,project_id,created_at,updated_at)
    VALUES (collection_a,'products',project_a,now(),now()), (collection_b,'products',project_b,now(),now());
    INSERT INTO devices (id,name,platform,project_id,registered_by_id,created_at,updated_at)
    VALUES (device_a,'Scanner','ANDROID',project_a,owner_uuid,now(),now());
    INSERT INTO documents (id,collection_id,data,created_at,updated_at)
    VALUES (doc,collection_a,'{"name":"Keyboard","quantity":20}',now(),now()),
           (gen_random_uuid(),collection_a,'{"title":"Inspect equipment","status":"TODO"}',now(),now());
    IF NOT EXISTS (SELECT FROM documents WHERE id=doc AND version=0 AND NOT deleted AND data->>'quantity'='20')
       OR NOT EXISTS (SELECT FROM documents WHERE collection_id=collection_a AND data->>'status'='TODO') THEN
        RAISE EXCEPTION 'UUID, JSON or document defaults failed';
    END IF;
    UPDATE documents SET deleted=true WHERE id=doc;
    IF NOT EXISTS (SELECT FROM documents WHERE id=doc AND deleted) THEN
        RAISE EXCEPTION 'Tombstone missing';
    END IF;

    INSERT INTO sync_operations (id,project_id,device_id,collection_id,document_id,type,payload,created_at)
    VALUES (operation,project_a,device_a,collection_a,gen_random_uuid(),'CREATE','{}',now());
    INSERT INTO change_log (id,cursor,project_id,collection_id,document_id,operation_type,version,created_at)
    VALUES (change_id,1,project_a,collection_a,doc,'DELETE',1,now()),
           (gen_random_uuid(),1,project_b,collection_b,gen_random_uuid(),'DELETE',1,now());

    PERFORM pg_temp.expect_violation(
        format('INSERT INTO sync_operations (id,project_id,device_id,collection_id,document_id,type,payload,created_at)
                VALUES(gen_random_uuid(),%L,%L,%L,gen_random_uuid(),''CREATE'',''{}'',now())',
               project_a, device_a, collection_b), 'fk_sync_operations_collection_project');
    PERFORM pg_temp.expect_violation(
        format('INSERT INTO change_log (id,cursor,project_id,collection_id,document_id,operation_type,version,created_at)
                VALUES(gen_random_uuid(),2,%L,%L,gen_random_uuid(),''DELETE'',1,now())',
               project_a, collection_b), 'fk_change_log_collection_project');
    PERFORM pg_temp.expect_violation(
        format('INSERT INTO users SELECT gen_random_uuid(),name,email,password_hash,role,created_at,updated_at FROM users WHERE id=%L',owner_uuid),
        'uk_user_email');
    PERFORM pg_temp.expect_violation(
        format('INSERT INTO collections (id,name,project_id,created_at,updated_at) VALUES(gen_random_uuid(),''products'',%L,now(),now())',project_a),
        'uk_collection_project_name');
    PERFORM pg_temp.expect_violation(
        format('INSERT INTO sync_operations SELECT * FROM sync_operations WHERE id=%L',operation), 'pk_sync_operations');
    PERFORM pg_temp.expect_violation(
        format('INSERT INTO change_log (id,cursor,project_id,collection_id,document_id,operation_type,version,created_at) VALUES(gen_random_uuid(),1,%L,%L,%L,''DELETE'',1,now())',project_a,collection_a,doc),
        'uk_change_log_project_cursor');
    PERFORM pg_temp.expect_violation(
        format('UPDATE users SET role=''INVALID'' WHERE id=%L', owner_uuid), 'ck_users_role');
    PERFORM pg_temp.expect_violation(
        format('UPDATE users SET email=''Mixed@example.invalid'' WHERE id=%L', owner_uuid), 'ck_users_email');
    PERFORM pg_temp.expect_violation(
        format('UPDATE users SET name='' '' WHERE id=%L', owner_uuid), 'ck_users_name');
    PERFORM pg_temp.expect_violation(
        format('UPDATE projects SET name='' '' WHERE id=%L', project_a), 'ck_projects_name');
    PERFORM pg_temp.expect_violation(
        format('UPDATE projects SET owner_id=gen_random_uuid() WHERE id=%L', project_a), 'fk_projects_owner');
    PERFORM pg_temp.expect_violation(
        format('UPDATE collections SET name='' '' WHERE id=%L', collection_a), 'ck_collections_name');
    PERFORM pg_temp.expect_violation(
        format('UPDATE devices SET name='' '' WHERE id=%L', device_a), 'ck_devices_name');
    PERFORM pg_temp.expect_violation(
        format('UPDATE devices SET platform=''INVALID'' WHERE id=%L', device_a), 'ck_devices_platform');
    PERFORM pg_temp.expect_violation(
        format('UPDATE documents SET collection_id=gen_random_uuid() WHERE id=%L', doc), 'fk_documents_collection');
    PERFORM pg_temp.expect_violation(
        format('UPDATE documents SET data=''42'' WHERE id=%L', doc), 'ck_documents_data_object');
    PERFORM pg_temp.expect_violation(
        format('UPDATE documents SET version=-1 WHERE id=%L', doc), 'ck_documents_version');
    PERFORM pg_temp.expect_violation(
        format('UPDATE sync_operations SET collection_id=%L WHERE id=%L', collection_b, operation), 'fk_sync_operations_collection_project');
    PERFORM pg_temp.expect_violation(
        format('UPDATE sync_operations SET project_id=%L, collection_id=%L WHERE id=%L', project_b, collection_b, operation), 'fk_sync_operations_device_project');
    PERFORM pg_temp.expect_violation(
        format('UPDATE sync_operations SET status=''INVALID'', processed_at=now() WHERE id=%L', operation), 'ck_sync_operations_status');
    PERFORM pg_temp.expect_violation(
        format('UPDATE sync_operations SET type=''INVALID'', base_version=0 WHERE id=%L', operation), 'ck_sync_operations_type');
    PERFORM pg_temp.expect_violation(
        format('UPDATE sync_operations SET base_version=-1 WHERE id=%L', operation), 'ck_sync_operations_base_version');
    PERFORM pg_temp.expect_violation(
        format('UPDATE sync_operations SET result_version=-1,status=''APPLIED'',processed_at=now() WHERE id=%L', operation), 'ck_sync_operations_result_version');
    PERFORM pg_temp.expect_violation(
        format('UPDATE sync_operations SET processed_at=now() WHERE id=%L', operation), 'ck_sync_operations_processed');
    PERFORM pg_temp.expect_violation(
        format('UPDATE sync_operations SET payload=''42'' WHERE id=%L', operation), 'ck_sync_operations_payload');
    PERFORM pg_temp.expect_violation(
        format('UPDATE change_log SET collection_id=%L WHERE id=%L', collection_b, change_id), 'fk_change_log_collection_project');
    PERFORM pg_temp.expect_violation(
        format('UPDATE change_log SET version=-1 WHERE id=%L', change_id), 'ck_change_log_version');
    PERFORM pg_temp.expect_violation(
        format('UPDATE change_log SET cursor=0 WHERE id=%L', change_id), 'ck_change_log_cursor');
    PERFORM pg_temp.expect_violation(
        format('UPDATE change_log SET operation_type=''INVALID'' WHERE id=%L', change_id), 'ck_change_log_operation_type');
    PERFORM pg_temp.expect_violation(
        format('UPDATE change_log SET snapshot=''[]'' WHERE id=%L', change_id), 'ck_change_log_snapshot');
END
$tests$;
ROLLBACK;
\echo Schema validation passed.
