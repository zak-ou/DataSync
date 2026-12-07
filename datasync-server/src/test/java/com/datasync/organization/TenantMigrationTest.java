package com.datasync.organization;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.PostgreSQLContainer;

import static org.assertj.core.api.Assertions.assertThat;

class TenantMigrationTest {
    @Test
    void backfillsOrganizationsWithoutChangingHistoricalSynchronizationRows() throws Exception {
        try (var database = new PostgreSQLContainer<>("postgres:17")) {
            database.start();
            var configuration = Flyway.configure().dataSource(database.getJdbcUrl(), database.getUsername(),
                    database.getPassword()).locations("classpath:db/migration");
            configuration.target("10").load().migrate();
            try (Connection connection = database.createConnection(""); Statement sql = connection.createStatement()) {
                sql.execute("""
                        INSERT INTO users VALUES ('00000000-0000-0000-0000-000000000001',
                            'Historical','history@example.com','hash','USER',now(),now());
                        INSERT INTO projects(id,name,owner_id,created_at,updated_at) VALUES
                            ('00000000-0000-0000-0000-000000000002','First','00000000-0000-0000-0000-000000000001',now(),now()),
                            ('00000000-0000-0000-0000-000000000003','Second','00000000-0000-0000-0000-000000000001',now(),now());
                        INSERT INTO devices(id,name,platform,project_id,registered_by_id,created_at,updated_at)
                            VALUES ('00000000-0000-0000-0000-000000000004','Device','WEB',
                            '00000000-0000-0000-0000-000000000002','00000000-0000-0000-0000-000000000001',now(),now());
                        INSERT INTO collections(id,name,project_id,created_at,updated_at)
                            VALUES ('00000000-0000-0000-0000-000000000005','Collection',
                            '00000000-0000-0000-0000-000000000002',now(),now());
                        INSERT INTO documents(id,collection_id,data,version,created_at,updated_at)
                            VALUES ('00000000-0000-0000-0000-000000000006','00000000-0000-0000-0000-000000000005',
                            '{"amount":2}',2,now(),now());
                        INSERT INTO sync_operations(id,project_id,device_id,collection_id,document_id,
                            type,payload,base_version,status,error_code,processed_at,created_at)
                            VALUES ('00000000-0000-0000-0000-000000000007','00000000-0000-0000-0000-000000000002',
                            '00000000-0000-0000-0000-000000000004','00000000-0000-0000-0000-000000000005',
                            '00000000-0000-0000-0000-000000000006','UPDATE','{"amount":3}',1,'CONFLICT',
                            'VERSION_MISMATCH',now(),now());
                        INSERT INTO sync_conflicts(id,project_id,collection_id,device_id,operation_id,document_id,
                            conflict_type,operation_type,strategy,status,base_version,server_version,server_deleted,
                            conflicting_fields,created_at)
                            VALUES ('00000000-0000-0000-0000-000000000008','00000000-0000-0000-0000-000000000002',
                            '00000000-0000-0000-0000-000000000005','00000000-0000-0000-0000-000000000004',
                            '00000000-0000-0000-0000-000000000007','00000000-0000-0000-0000-000000000006',
                            'UPDATE_UPDATE','UPDATE','MANUAL','PENDING',1,2,false,'[]',now());
                        INSERT INTO change_log(id, cursor, project_id, collection_id, document_id, operation_type,
                            snapshot, version, created_at) VALUES ('00000000-0000-0000-0000-000000000009', 7,
                            '00000000-0000-0000-0000-000000000002','00000000-0000-0000-0000-000000000005',
                            '00000000-0000-0000-0000-000000000006','UPDATE','{"amount":2}',2,now());
                        UPDATE project_sync_state SET last_cursor=7 WHERE project_id='00000000-0000-0000-0000-000000000002';
                        """);
                String historical = snapshots(sql);
                configuration.target("11").load().migrate();
                assertThat(snapshots(sql)).isEqualTo(historical);
                assertThat(single(sql, """
                        select count(distinct p.organization_id) || ':' || count(*) from projects p
                        join organization_members m on m.organization_id=p.organization_id and m.role='OWNER'
                        where m.user_id=p.owner_id
                        """)).isEqualTo("1:2");
            }
        }
    }

    private String snapshots(Statement sql) throws SQLException {
        return single(sql, """
                select concat_ws('|',
                    (select string_agg(id::text,',' order by id) from projects),
                    (select jsonb_agg(to_jsonb(t) order by id)::text from devices t),
                    (select jsonb_agg(to_jsonb(t) order by id)::text from collections t),
                    (select jsonb_agg(to_jsonb(t) order by id)::text from documents t),
                    (select jsonb_agg(to_jsonb(t) order by id)::text from sync_operations t),
                    (select jsonb_agg(to_jsonb(t) order by id)::text from sync_conflicts t),
                    (select jsonb_agg(to_jsonb(t) order by id)::text from change_log t),
                    (select jsonb_agg(to_jsonb(t) order by project_id)::text from project_sync_state t))
                """);
    }

    private String single(Statement statement, String query) throws SQLException {
        try (ResultSet rows = statement.executeQuery(query)) {
            assertThat(rows.next()).isTrue();
            return rows.getString(1);
        }
    }
}
