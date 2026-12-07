package com.datasync.sync;

import com.datasync.document.repository.DocumentRepository;
import com.datasync.support.PostgresTestConfiguration;
import com.datasync.sync.enums.OperationStatus;
import com.datasync.sync.repository.ChangeLogRepository;
import com.datasync.sync.repository.SyncOperationRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static org.assertj.core.api.Assertions.*;
import static org.awaitility.Awaitility.await;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "datasync.security.jwt.secret=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=",
        "datasync.sync.max-batch-size=4",
        "datasync.sync.max-request-bytes=400000"
})
@AutoConfigureMockMvc
@Import(PostgresTestConfiguration.class)
class PushIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired DocumentRepository documents;
    @Autowired SyncOperationRepository operations;
    @Autowired ChangeLogRepository changes;
    @Autowired DataSource source;
    @Autowired JdbcTemplate jdbc;
    @Autowired JwtEncoder encoder;
    @Autowired JwtDecoder decoder;

    @Test
    void createsReplacesAndDeletesWithAnAtomicAuditForEachOperation() throws Exception {
        Scope scope = scope(account());
        UUID doc = UUID.randomUUID();
        long journalSize = changes.count();
        var create = operation(scope, doc, "CREATE", null, data(1).put("old", true));
        assertApplied(result(push(scope, create), 0), 0);
        assertThat(storedOperation(create).getStatus()).isEqualTo(OperationStatus.APPLIED);
        assertThat(documents.findById(doc).orElseThrow().getVersion()).isZero();

        var update = operation(scope, doc, "UPDATE", 0L, data(2));
        assertApplied(result(push(scope, update), 0), 1);
        assertThat(documents.findById(doc).orElseThrow().getData()).isEqualTo(data(2));
        assertThat(storedOperation(update).getResultVersion()).isEqualTo(1L);

        var delete = operation(scope, doc, "DELETE", 1L, null);
        assertApplied(result(push(scope, delete), 0), 2);
        var tombstone = documents.findById(doc).orElseThrow();
        assertThat(tombstone.isDeleted()).isTrue();
        assertThat(tombstone.getData()).isEqualTo(data(2));
        assertThat(storedOperation(delete).getProcessedAt()).isNotNull();
        assertThat(changes.count()).isEqualTo(journalSize + 3);
        var journal = changes.findByProjectIdAndCursorGreaterThanOrderByCursorAsc(scope.project(), 0L,
                org.springframework.data.domain.PageRequest.of(0, 10)).getContent();
        assertThat(journal).extracting(com.datasync.sync.entity.ChangeLog::getCursor).containsExactly(1L, 2L, 3L);
        assertThat(journal.get(0).getSnapshot()).isEqualTo(data(1).put("old", true));
        assertThat(journal.get(1).getSnapshot()).isEqualTo(data(2));
        assertThat(journal.get(2).getSnapshot()).isNull();
        assertThat(push(scope, create, update, delete).path("replayedOperations").asInt()).isEqualTo(3);
        assertThat(changes.count()).isEqualTo(journalSize + 3);
        assertThat(jdbc.queryForObject("select last_sync_at is not null from devices where id = ?",
                Boolean.class, scope.device())).isTrue();
    }

    @Test
    void returnsOrderedPartialResultsAndStoresRepresentableBusinessOutcomes() throws Exception {
        Scope scope = scope(account());
        UUID stale = seed(scope, 3);
        assertApplied(result(push(scope, operation(scope, stale, "UPDATE", 0L, data(4))), 0), 1);
        UUID removed = seed(scope, 5);
        var create = operation(scope, UUID.randomUUID(), "CREATE", null, data(6));
        var conflict = operation(scope, stale, "UPDATE", 0L, data(7));
        var delete = operation(scope, removed, "DELETE", 0L, null);
        var invalid = operation(scope, UUID.randomUUID(), "UPDATE", null, data(8));
        JsonNode response = push(scope, create, conflict, delete, invalid);
        assertThat(response.path("totalOperations").asInt()).isEqualTo(4);
        assertThat(response.path("appliedOperations").asInt()).isEqualTo(2);
        assertThat(response.path("conflictOperations").asInt()).isOne();
        assertThat(response.path("rejectedOperations").asInt()).isOne();
        assertThat(response.path("failedOperations").asInt()).isZero();
        assertApplied(result(response, 0), 0);
        assertError(result(response, 1), "CONFLICT", "VERSION_MISMATCH");
        assertThat(result(response, 1).path("currentVersion").asLong()).isOne();
        assertApplied(result(response, 2), 1);
        assertError(result(response, 3), "REJECTED", "INVALID_BASE_VERSION");
        assertThat(result(response, 3).path("operationId").asText()).isEqualTo(invalid.path("operationId").asText());
        assertThat(storedOperation(conflict).getStatus()).isEqualTo(OperationStatus.CONFLICT);
        assertThat(storedOperation(conflict).getResultVersion()).isNull();
        assertThat(documents.findById(stale).orElseThrow().getData()).isEqualTo(data(4));
        assertThat(operations.existsById(id(invalid, "operationId"))).isFalse();
    }

    @Test
    void rejectsMissingAndDeletedDocumentsAndLeavesStrictCreatesUnchanged() throws Exception {
        Scope scope = scope(account());
        UUID existing = seed(scope, 3);
        var missing = operation(scope, UUID.randomUUID(), "DELETE", 0L, null);
        assertError(result(push(scope, missing), 0), "REJECTED", "DOCUMENT_NOT_FOUND");
        assertThat(storedOperation(missing).getStatus()).isEqualTo(OperationStatus.REJECTED);
        assertError(result(push(scope, operation(scope, existing, "CREATE", null, data(99))), 0),
                "CONFLICT", "DOCUMENT_ALREADY_EXISTS");
        assertThat(documents.findById(existing).orElseThrow().getData()).isEqualTo(data(3));
        assertApplied(result(push(scope, operation(scope, existing, "DELETE", 0L, null)), 0), 1);
        assertError(result(push(scope, operation(scope, existing, "UPDATE", 1L, data(2))), 0),
                "CONFLICT", "DOCUMENT_DELETED");
    }

    @Test
    void noOpAndBusinessFailuresDoNotAdvanceTheProjectCursor() throws Exception {
        Scope scope = scope(account());
        assertThat(cursor(scope)).isZero();
        UUID doc = seed(scope, 1);
        var noOp = operation(scope, doc, "UPDATE", 0L, data(1));
        assertApplied(result(push(scope, noOp), 0), 0);
        assertError(result(push(scope, operation(scope, doc, "UPDATE", 9L, data(2))), 0),
                "REJECTED", "INVALID_BASE_VERSION");
        assertError(result(push(scope, operation(scope, UUID.randomUUID(), "DELETE", 0L, null)), 0),
                "REJECTED", "DOCUMENT_NOT_FOUND");
        assertThat(cursor(scope)).isOne();
        assertThat(changes.findFirstByProjectIdOrderByCursorDesc(scope.project()).orElseThrow().getCursor()).isOne();
    }

    @Test
    void journalInsertFailureRollsBackCursorDocumentAndReservation() throws Exception {
        Scope scope = scope(account());
        UUID doc = UUID.randomUUID();
        var create = operation(scope, doc, "CREATE", null, data(1));
        jdbc.execute("alter table change_log add constraint test_abort_change check (document_id <> '" + doc + "')");
        try {
            assertError(result(push(scope, create), 0), "FAILED", "INTERNAL_ERROR");
            assertThat(cursor(scope)).isZero();
            assertThat(documents.existsById(doc)).isFalse();
            assertThat(operations.existsById(id(create, "operationId"))).isFalse();
        } finally {
            jdbc.execute("alter table change_log drop constraint test_abort_change");
        }
        assertApplied(result(push(scope, create), 0), 0);
        assertThat(cursor(scope)).isOne();
    }

    @Test
    void uncommittedCursorBlocksOnlyItsProjectAndIsReusedAfterRollback() throws Exception {
        String token = account();
        Scope scope = scope(token);
        Scope other = scope(token);
        var first = operation(scope, UUID.randomUUID(), "CREATE", null, data(1));
        var second = operation(scope, UUID.randomUUID(), "CREATE", null, data(2));
        try (var pool = Executors.newFixedThreadPool(2); var lock = source.getConnection();
                var allocate = lock.prepareStatement("update project_sync_state set last_cursor = 1 where project_id = ?")) {
            lock.setAutoCommit(false);
            allocate.setObject(1, scope.project());
            allocate.executeUpdate();
            Future<JsonNode> a = pool.submit(() -> result(push(scope, first), 0));
            Future<JsonNode> b = pool.submit(() -> result(push(scope, second), 0));
            try {
                await().atMost(15, TimeUnit.SECONDS).untilAsserted(() -> assertThat(jdbc.queryForObject("""
                        select count(*) from pg_stat_activity where datname = current_database()
                          and wait_event_type = 'Lock' and query ilike 'update project_sync_state%'
                        """, Long.class)).isEqualTo(2));
                assertThat(cursor(scope)).isZero();
                assertThat(changes.findFirstByProjectIdOrderByCursorDesc(scope.project())).isEmpty();
                pull(scope, scope.device().toString(), "0", "1").andExpect(status().isOk())
                        .andExpect(jsonPath("$.count").value(0));
                seed(other, 3);
                assertThat(cursor(other)).isOne();
            } finally {
                lock.rollback();
            }
            assertApplied(a.get(15, TimeUnit.SECONDS), 0);
            assertApplied(b.get(15, TimeUnit.SECONDS), 0);
        }
        var page = org.springframework.data.domain.PageRequest.of(0, 1);
        var head = changes.findByProjectIdAndCursorGreaterThanOrderByCursorAsc(scope.project(), 0L, page);
        assertThat(head.hasNext()).isTrue();
        assertThat(head.getContent().getFirst().getCursor()).isOne();
        var tail = changes.findByProjectIdAndCursorGreaterThanOrderByCursorAsc(scope.project(), 1L, page);
        assertThat(tail.getContent().getFirst().getCursor()).isEqualTo(2);
        assertThat(tail.hasNext()).isFalse();
        pull(scope, scope.device().toString(), "1", "1").andExpect(status().isOk())
                .andExpect(jsonPath("$.nextCursor").value(2));
    }

    private long cursor(Scope scope) {
        return jdbc.queryForObject("select last_cursor from project_sync_state where project_id = ?",
                Long.class, scope.project());
    }

    @Test
    void replaysSequentialDuplicatesAndRejectsAdditionalMutationsForTheSameDocument() throws Exception {
        Scope scope = scope(account());
        UUID doc = UUID.randomUUID();
        var create = operation(scope, doc, "CREATE", null, data(1));
        var update = operation(scope, doc, "UPDATE", 0L, data(2));
        var response = push(scope, create, update);
        assertApplied(result(response, 0), 0);
        assertError(result(response, 1), "REJECTED", "REPEATED_DOCUMENT");
        var replay = result(push(scope, create), 0);
        assertApplied(replay, 0);
        assertThat(replay.path("replayed").asBoolean()).isTrue();
        Scope other = scope(account());
        var reuse = operation(other, UUID.randomUUID(), "CREATE", null, data(4));
        reuse.set("operationId", create.get("operationId"));
        JsonNode duplicated = result(push(other, reuse), 0);
        assertError(duplicated, "REJECTED", "IDEMPOTENCY_KEY_REUSED");
        assertThat(duplicated.has("currentVersion")).isFalse();
        assertThat(documents.existsById(id(reuse, "documentId"))).isFalse();
        assertThat(documents.findById(doc).orElseThrow().getVersion()).isZero();
    }

    @Test
    void replaysAllAppliedVersionsAfterTheDocumentHasBeenDeleted() throws Exception {
        Scope scope = scope(account());
        UUID doc = UUID.randomUUID();
        var create = operation(scope, doc, "CREATE", null, data(1));
        create.withObject("data").putObject("attributes").put("a", true).putNull("z");
        var createAgain = create.deepCopy();
        createAgain.set("data", json.readTree("{\"attributes\":{\"z\":null,\"a\":true},\"stock\":1.000}"));
        var update = operation(scope, doc, "UPDATE", 0L, data(2));
        var batch = push(scope, create, createAgain);
        assertThat(batch.path("replayedOperations").asInt()).isOne();

        var updateBatch = push(scope, createAgain, update);
        assertThat(result(updateBatch, 0).path("replayed").asBoolean()).isTrue();
        assertApplied(result(updateBatch, 1), 1);
        var delete = operation(scope, doc, "DELETE", 1L, null);
        assertApplied(result(push(scope, delete), 0), 2);

        var replay = push(scope, createAgain, update, delete);
        assertThat(replay.path("replayedOperations").asInt()).isEqualTo(3);
        for (int version = 0; version < 3; version++) {
            assertApplied(result(replay, version), version);
        }
        assertThat(documents.findById(doc).orElseThrow().getVersion()).isEqualTo(2);
        assertThat(storedOperation(create).getRequestFingerprint()).matches("[0-9a-f]{64}");
        assertThat(storedOperation(create).getFingerprintVersion()).isOne();
    }

    @Test
    void replaysHistoricalConflictAndRejectionAfterDocumentChanges() throws Exception {
        Scope scope = scope(account());
        UUID doc = UUID.randomUUID();
        var rejected = operation(scope, doc, "DELETE", 0L, null);
        assertError(result(push(scope, rejected), 0), "REJECTED", "DOCUMENT_NOT_FOUND");
        var create = operation(scope, doc, "CREATE", null, data(1));
        assertApplied(result(push(scope, create), 0), 0);
        assertApplied(result(push(scope, operation(scope, doc, "UPDATE", 0L, data(3))), 0), 1);
        var conflict = operation(scope, doc, "UPDATE", 0L, data(2));
        assertThat(result(push(scope, conflict), 0).path("currentVersion").longValue()).isOne();
        assertApplied(result(push(scope, operation(scope, doc, "UPDATE", 1L, data(4))), 0), 2);

        var replay = push(scope, rejected, conflict);
        assertThat(replay.path("replayedOperations").intValue()).isEqualTo(2);
        assertError(result(replay, 0), "REJECTED", "DOCUMENT_NOT_FOUND");
        assertError(result(replay, 1), "CONFLICT", "VERSION_MISMATCH");
        assertThat(result(replay, 1).get("currentVersion").longValue()).isOne();
    }

    @Test
    void rejectsReuseAcrossDevicesAndCollectionsAndChecksMembershipAgain() throws Exception {
        Scope scope = scope(account());
        String path = "/api/v1/projects/" + scope.project();
        UUID device = id(apiPost(path + "/devices", scope.token(),
                Map.of("name", "Backup", "platform", "ANDROID"), 201), "id");
        UUID collection = id(apiPost(path + "/collections", scope.token(), Map.of("name", "backup"), 201), "id");
        var original = operation(scope, UUID.randomUUID(), "CREATE", null, data(1));
        assertApplied(result(push(scope, original), 0), 0);

        Scope otherDevice = new Scope(scope.token(), scope.project(), device, scope.collection());
        assertError(result(push(otherDevice, original), 0), "REJECTED", "IDEMPOTENCY_KEY_REUSED");
        assertError(result(push(scope, original.deepCopy().put("collectionId", collection.toString())), 0),
                "REJECTED", "IDEMPOTENCY_KEY_REUSED");
        String successorToken = account();
        UUID successor = UUID.fromString(decoder.decode(successorToken).getSubject());
        UUID organization = jdbc.queryForObject("select organization_id from projects where id=?", UUID.class, scope.project());
        UUID membership = jdbc.queryForObject("""
                select id from organization_members where organization_id=? and role='OWNER'
                """, UUID.class, organization);
        jdbc.update("insert into organization_members(organization_id,user_id,role) values (?,?,'ADMIN')",
                organization, successor);
        jdbc.update("update projects set owner_id = ? where id = ?", successor, scope.project());
        send(scope, body(scope, original)).andExpect(status().isOk())
                .andExpect(jsonPath("$.replayedOperations").value(1));
        String organizationPath = "/api/v1/organizations/" + organization;
        mvc.perform(post(organizationPath + "/transfer-ownership")
                .header("Authorization", "Bearer " + scope.token()).contentType(APPLICATION_JSON)
                .content(json.createObjectNode().put("newOwnerUserId", successor.toString()).toString()))
                .andExpect(status().isNoContent());
        mvc.perform(delete(organizationPath + "/members/" + membership)
                .header("Authorization", "Bearer " + successorToken)).andExpect(status().isNoContent());
        send(scope, body(scope, original)).andExpect(status().isNotFound());
    }

    @Test
    void legacyAndPendingRowsRemainReservedWithoutReexecuting() throws Exception {
        Scope scope = scope(account());
        UUID doc = UUID.randomUUID();
        var legacy = operation(scope, doc, "CREATE", null, data(1));
        var pending = operation(scope, doc, "CREATE", null, data(2));
        for (var entry : List.of(legacy, pending)) {
            jdbc.update("""
                    insert into sync_operations
                        (id, project_id, device_id, collection_id, document_id, type, payload, status, created_at)
                    values (?, ?, ?, ?, ?, 'CREATE', cast(? as jsonb), 'PENDING', now())
                    """, id(entry, "operationId"), scope.project(), scope.device(), scope.collection(), doc,
                    entry.get("data").toString());
        }
        jdbc.update("update sync_operations set status = 'APPLIED', processed_at = now(), result_version = 0 where id = ?",
                id(legacy, "operationId"));
        var replay = push(scope, legacy, pending);
        assertError(result(replay, 0), "REJECTED", "LEGACY_OPERATION_RESULT_UNAVAILABLE");
        assertError(result(replay, 1), "FAILED", "OPERATION_IN_PROGRESS");
        assertThat(result(replay, 1).path("retryable").asBoolean()).isTrue();
        assertThat(documents.existsById(doc)).isFalse();
    }

    @Test
    void databasePrimaryKeyStopsTwoSimultaneousReservations() throws Exception {
        Scope scope = scope(account());
        var create = operation(scope, UUID.randomUUID(), "CREATE", null, data(1));
        List<JsonNode> results = blockedPair("LOCK TABLE sync_operations IN SHARE MODE",
                "insert into sync_operations%", () -> result(push(scope, create), 0), () -> result(push(scope, create), 0));
        results.forEach(result -> assertApplied(result, 0));
        assertThat(results.stream().map(result -> result.path("replayed").asBoolean()))
                .containsExactlyInAnyOrder(true, false);
        assertThat(documents.findById(id(create, "documentId")).orElseThrow().getVersion()).isZero();
    }

    @Test
    void competingFingerprintsCannotMutateTwice() throws Exception {
        Scope scope = scope(account());
        UUID doc = seed(scope, 0);
        var first = operation(scope, doc, "UPDATE", 0L, data(1));
        var second = first.deepCopy();
        second.set("data", data(2));
        List<JsonNode> results = blockedPair("LOCK TABLE sync_operations IN SHARE MODE",
                "insert into sync_operations%", () -> result(push(scope, first), 0), () -> result(push(scope, second), 0));
        boolean firstWon = results.getFirst().path("status").asText().equals("APPLIED");
        assertApplied(results.get(firstWon ? 0 : 1), 1);
        assertError(results.get(firstWon ? 1 : 0), "REJECTED", "IDEMPOTENCY_KEY_REUSED");
        var stored = documents.findById(doc).orElseThrow();
        assertThat(stored.getVersion()).isOne();
        assertThat(stored.getData()).isEqualTo(data(firstWon ? 1 : 2));
        assertError(result(push(scope, firstWon ? second : first), 0), "REJECTED", "IDEMPOTENCY_KEY_REUSED");
    }

    @Test
    void reservationTimeoutAllowsSameOperationToBeRetried() throws Exception {
        Scope scope = scope(account());
        var create = operation(scope, UUID.randomUUID(), "CREATE", null, data(1));
        try (var gate = source.getConnection(); var statement = gate.createStatement()) {
            gate.setAutoCommit(false);
            statement.execute("LOCK TABLE sync_operations IN SHARE MODE");
            try {
                var result = result(push(scope, create), 0);
                assertError(result, "FAILED", "OPERATION_IN_PROGRESS");
                assertThat(result.path("retryable").asBoolean()).isTrue();
            } finally {
                gate.rollback();
            }
        }
        assertThat(operations.existsById(id(create, "operationId"))).isFalse();
        assertApplied(result(push(scope, create), 0), 0);
    }

    @Test
    void staleConcurrentUpdateRollsBackBeforePersistingItsConflict() throws Exception {
        Scope scope = scope(account());
        UUID doc = seed(scope, 1);
        var first = operation(scope, doc, "UPDATE", 0L, data(2));
        var second = operation(scope, doc, "UPDATE", 0L, data(3));
        List<JsonNode> results = blockedPair("SELECT id FROM documents WHERE id = '" + doc + "' FOR UPDATE",
                "update documents%", () -> result(push(scope, first), 0), () -> result(push(scope, second), 0));
        assertThat(results.stream().map(result -> result.path("status").asText()))
                .containsExactlyInAnyOrder("APPLIED", "CONFLICT");
        JsonNode conflict = results.stream().filter(result -> result.has("errorCode")).findFirst().orElseThrow();
        assertError(conflict, "CONFLICT", "CONCURRENT_MODIFICATION");
        assertThat(conflict.path("currentVersion").asLong()).isOne();
        var stored = documents.findById(doc).orElseThrow();
        assertThat(stored.getVersion()).isOne();
        int expected = results.getFirst().path("status").asText().equals("APPLIED") ? 2 : 3;
        assertThat(stored.getData()).isEqualTo(data(expected));
    }

    @Test
    void recordingFailureRollsBackMutationAndLeavesNeighboringOperationsCommitted() throws Exception {
        Scope scope = scope(account());
        var first = operation(scope, UUID.randomUUID(), "CREATE", null, data(1));
        var broken = operation(scope, UUID.randomUUID(), "CREATE", null, data(2));
        var last = operation(scope, UUID.randomUUID(), "CREATE", null, data(3));
        var conflictDocument = seed(scope, 4);
        assertApplied(result(push(scope, operation(scope, conflictDocument, "UPDATE", 0L, data(6))), 0), 1);
        var conflict = operation(scope, conflictDocument, "UPDATE", 0L, data(5));
        jdbc.execute("alter table sync_operations add constraint test_push_fail_completion check (id <> '"
                + id(broken, "operationId") + "' or status <> 'APPLIED')");
        try {
            var response = push(scope, first, broken, conflict, last);
            assertApplied(result(response, 0), 0);
            assertError(result(response, 1), "FAILED", "INTERNAL_ERROR");
            assertThat(result(response, 1).path("retryable").asBoolean()).isTrue();
            assertError(result(response, 2), "CONFLICT", "VERSION_MISMATCH");
            assertApplied(result(response, 3), 0);
            assertThat(operations.existsById(id(broken, "operationId"))).isFalse();
            assertThat(documents.existsById(id(broken, "documentId"))).isFalse();
            assertThat(documents.existsById(id(first, "documentId"))).isTrue();
            assertThat(documents.existsById(id(last, "documentId"))).isTrue();
        } finally {
            jdbc.execute("alter table sync_operations drop constraint test_push_fail_completion");
        }
        var retried = push(scope, first, broken, conflict, last);
        assertThat(retried.path("replayedOperations").asInt()).isEqualTo(3);
        assertApplied(result(retried, 1), 0);
        assertThat(result(retried, 1).path("replayed").asBoolean()).isFalse();
        assertError(result(retried, 2), "CONFLICT", "VERSION_MISMATCH");
        assertThat(result(retried, 2).path("replayed").asBoolean()).isTrue();
    }

    @Test
    void enforcesProjectDeviceCollectionAndDocumentScopes() throws Exception {
        String token = account();
        Scope scope = scope(token);
        Scope sameOwner = scope(token);
        Scope foreign = scope(account());
        var create = operation(scope, UUID.randomUUID(), "CREATE", null, data(1));
        send(new Scope(token, foreign.project(), foreign.device(), foreign.collection()), body(foreign, create))
                .andExpect(status().isNotFound());
        send(scope, body(sameOwner, create)).andExpect(status().isNotFound());
        send(scope, body(foreign, create)).andExpect(status().isNotFound());
        var foreignCollection = create.deepCopy().put("collectionId", sameOwner.collection().toString());
        assertError(result(push(scope, foreignCollection), 0), "REJECTED", "COLLECTION_NOT_FOUND");
        assertThat(operations.existsById(id(foreignCollection, "operationId"))).isFalse();
        UUID anotherDocument = seed(sameOwner, 2);
        var wrongDocument = operation(scope, anotherDocument, "UPDATE", 0L, data(8));
        var result = result(push(scope, wrongDocument), 0);
        assertError(result, "REJECTED", "DOCUMENT_NOT_FOUND");
        assertThat(result.has("currentVersion")).isFalse();
        assertThat(documents.findById(anotherDocument).orElseThrow().getData()).isEqualTo(data(2));
        assertThat(documents.existsById(id(create, "documentId"))).isFalse();
    }

    @Test
    void checksJwtOnPushAndPull() throws Exception {
        Scope scope = scope(account());
        var create = operation(scope, UUID.randomUUID(), "CREATE", null, data(1));
        String body = body(scope, create);
        send(new Scope(null, scope.project(), scope.device(), scope.collection()), body).andExpect(status().isUnauthorized());
        String token = scope.token();
        int signature = token.lastIndexOf('.') + 1;
        String invalidSignature = token.substring(0, signature) + (token.charAt(signature) == 'A' ? "B" : "A")
                + token.substring(signature + 1);
        for (String invalid : List.of(invalidSignature, sign(token, "datasync-platform", -60), sign(token, "invalid", 60))) {
            send(new Scope(invalid, scope.project(), scope.device(), scope.collection()), body)
                    .andExpect(status().isUnauthorized());
        }
        mvc.perform(get("/api/v1/projects/" + scope.project() + "/sync/pull")
                .header("Authorization", "Bearer " + token)).andExpect(status().isBadRequest());
        assertThat(documents.existsById(id(create, "documentId"))).isFalse();
    }

    @Test
    void enforcesEnvelopeBodyDocumentAndParserLimits() throws Exception {
        Scope scope = scope(account());
        send(scope, "{").andExpect(status().isBadRequest());
        send(scope, "{\"deviceId\":\"" + scope.device() + "\",\"operations\":[{\"data\":{\"x\":1,\"x\":2}}]}")
                .andExpect(status().isBadRequest());
        send(scope, body(scope)).andExpect(status().isBadRequest());
        send(scope, body(scope, data(1), data(2), data(3), data(4), data(5))).andExpect(status().isBadRequest());
        send(scope, " ".repeat(400001)).andExpect(status().isPayloadTooLarge());
        var tooBig = operation(scope, UUID.randomUUID(), "CREATE", null, json.createObjectNode().put("x", "a".repeat(262145)));
        ObjectNode deep = json.createObjectNode();
        var child = deep;
        for (int i = 0; i < 32; i++) {
            child = child.putObject("x");
        }
        var tooDeep = operation(scope, UUID.randomUUID(), "CREATE", null, deep);
        for (var result : push(scope, tooBig, tooDeep).path("results")) {
            assertError(result, "REJECTED", "INVALID_PAYLOAD");
        }
        var parserDeep = "{\"deviceId\":\"" + scope.device() + "\",\"operations\":["
                + "[".repeat(165) + "0" + "]".repeat(165) + "]}";
        send(scope, parserDeep).andExpect(status().isBadRequest());
    }

    @Test
    void pullPaginatesSnapshotsAndTombstonesAndRepeatsWithoutChangingLastSync() throws Exception {
        Scope scope = scope(account());
        var empty = read(pull(scope, scope.device().toString(), "0", "1").andExpect(status().isOk()));
        assertThat(empty.path("count").asInt()).isZero();
        UUID doc = seed(scope, 1);
        assertApplied(result(push(scope, operation(scope, doc, "UPDATE", 0L, data(2))), 0), 1);
        assertApplied(result(push(scope, operation(scope, doc, "DELETE", 1L, null)), 0), 2);
        var before = jdbc.queryForMap("select last_sync_at from devices where id = ?", scope.device());
        UUID secondDevice = id(apiPost("/api/v1/projects/" + scope.project() + "/devices", scope.token(),
                Map.of("name", "Second scanner", "platform", "ANDROID"), 201), "id");
        var first = read(pull(scope, scope.device().toString(), null, "2").andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store")));
        assertThat(first.path("nextCursor").asLong()).isEqualTo(2);
        assertThat(first.path("hasMore").asBoolean()).isTrue();
        assertThat(first.path("count").asInt()).isEqualTo(2);
        assertThat(first.path("changes").get(0).path("snapshot")).isEqualTo(data(1));
        assertThat(first.path("changes").get(1).path("snapshot")).isEqualTo(data(2));
        assertThat(read(pull(scope, scope.device().toString(), "0", "2").andExpect(status().isOk()))).isEqualTo(first);
        assertThat(read(pull(scope, secondDevice.toString(), "0", "2").andExpect(status().isOk()))).isEqualTo(first);
        var last = read(pull(scope, scope.device().toString(), "2", null).andExpect(status().isOk()));
        assertThat(last.path("nextCursor").asLong()).isEqualTo(3);
        assertThat(last.path("hasMore").asBoolean()).isFalse();
        assertThat(last.path("changes").get(0).path("snapshot").isNull()).isTrue();
        assertThat(last.path("changes").get(0).path("operationType").asText()).isEqualTo("DELETE");
        pull(scope, scope.device().toString(), "3", "1").andExpect(status().isOk())
                .andExpect(jsonPath("$.nextCursor").value(3)).andExpect(jsonPath("$.count").value(0));
        assertThat(jdbc.queryForMap("select last_sync_at from devices where id = ?", scope.device())).isEqualTo(before);
    }

    @Test
    void pullValidatesIdentityDeviceAndCursorBeforeReturningAnyData() throws Exception {
        Scope scope = scope(account());
        Scope other = scope(account());
        seed(other, 1);
        String device = scope.device().toString();
        for (String invalid : List.of("-1", "9223372036854775808", "", "text")) {
            pull(scope, device, invalid, "1").andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errorCode").value("INVALID_CURSOR"));
        }
        for (String invalid : List.of("0", "501", "", "99999999999")) {
            pull(scope, device, "0", invalid).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errorCode").value("INVALID_PULL_LIMIT"));
        }
        pull(scope, null, null, null).andExpect(status().isBadRequest());
        pull(scope, other.device().toString(), "0", "1").andExpect(status().isNotFound());
        pull(new Scope(scope.token(), other.project(), other.device(), other.collection()),
                other.device().toString(), "0", "1").andExpect(status().isNotFound());
        pull(new Scope(null, scope.project(), scope.device(), scope.collection()), device, "0", "1")
                .andExpect(status().isUnauthorized());
        pull(scope, device, "1", "1").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("CURSOR_AHEAD_OF_SERVER"));
    }

    @Test
    void pullReturnsOnlyAByteBoundedPrefixAndContinuesWithoutLosingChanges() throws Exception {
        Scope scope = scope(account());
        String payload = json.createObjectNode().put("description", "x".repeat(250_000)).toString();
        jdbc.update("""
                insert into change_log(id, cursor, project_id, collection_id, document_id,
                    operation_type, snapshot, version, created_at)
                select gen_random_uuid(), n, ?, ?, gen_random_uuid(), 'CREATE', cast(? as jsonb), 0, now()
                from generate_series(1,20) n
                """, scope.project(), scope.collection(), payload);
        jdbc.update("update project_sync_state set last_cursor=20 where project_id=?", scope.project());
        String device = scope.device().toString();
        var first = read(pull(scope, device, "0", "500").andExpect(status().isOk()));
        assertThat(first.path("count").asInt()).isEqualTo(16);
        assertThat(first.path("nextCursor").asLong()).isEqualTo(16);
        assertThat(first.path("hasMore").asBoolean()).isTrue();
        var rest = read(pull(scope, device, "16", "500").andExpect(status().isOk()));
        assertThat(rest.path("count").asInt()).isEqualTo(4);
        assertThat(rest.path("nextCursor").asLong()).isEqualTo(20);
        assertThat(rest.path("hasMore").asBoolean()).isFalse();
    }

    private ResultActions pull(Scope scope, String device, String cursor, String limit) throws Exception {
        var request = get("/api/v1/projects/" + scope.project() + "/sync/pull");
        if (scope.token() != null) {
            request.header("Authorization", "Bearer " + scope.token());
        }
        if (device != null) {
            request.param("deviceId", device);
        }
        if (cursor != null) {
            request.param("cursor", cursor);
        }
        if (limit != null) {
            request.param("limit", limit);
        }
        return mvc.perform(request);
    }

    @Test
    void manualResolutionIsIdempotentAndPushReplayKeepsPendingHistory() throws Exception {
        Scope scope = scope(account());
        UUID doc = seed(scope, 1);
        assertApplied(result(push(scope, operation(scope, doc, "UPDATE", 0L, data(2))), 0), 1);
        var pending = operation(scope, doc, "UPDATE", 0L, data(3));
        var first = result(push(scope, pending), 0);
        assertError(first, "CONFLICT", "VERSION_MISMATCH");
        String path = conflictPath(scope) + "/" + id(first, "conflictId");
        mvc.perform(get(conflictPath(scope)).param("status", "PENDING").header("Authorization", "Bearer " + scope.token()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].serverSnapshot").doesNotExist());
        mvc.perform(get(path).header("Authorization", "Bearer " + scope.token()))
                .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.baseSnapshot.stock").value(1))
                .andExpect(jsonPath("$.serverSnapshot.stock").value(2));
        var request = json.createObjectNode().put("resolutionId", UUID.randomUUID().toString())
                .put("decision", "USE_CUSTOM").put("expectedServerVersion", 0L);
        request.set("resolvedData", data(4));
        resolve(scope, path, request).andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("RESOLUTION_STALE"));
        request.put("expectedServerVersion", 1L);
        var result = read(resolve(scope, path, request).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("MANUALLY_RESOLVED"))
                .andExpect(jsonPath("$.resolvedVersion").value(2)));
        assertThat(read(resolve(scope, path, request).andExpect(status().isOk()))).isEqualTo(result);
        request.set("resolvedData", data(5));
        resolve(scope, path, request).andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("RESOLUTION_ID_REUSED"));
        assertThat(cursor(scope)).isEqualTo(3);
        var replay = result(push(scope, pending), 0);
        assertThat(replay.path("replayed").asBoolean()).isTrue();
        assertThat(replay.path("resolution").path("status").asText()).isEqualTo("PENDING");
        assertThat(replay.path("conflictId")).isEqualTo(first.path("conflictId"));
        Scope other = scope(account());
        mvc.perform(get(path).header("Authorization", "Bearer " + other.token())).andExpect(status().isNotFound());
    }

    @Test
    void configuredStrategiesMergeDiscardAndApplyUpdatesWithoutExtraReplays() throws Exception {
        Scope scope = scope(account());
        UUID doc = seed(scope, 1);
        assertApplied(result(push(scope, operation(scope, doc, "UPDATE", 0L, data(2))), 0), 1);
        setStrategy(scope, "SERVER_WINS");
        var discarded = result(push(scope, operation(scope, doc, "UPDATE", 0L, data(9))), 0);
        assertError(discarded, "CONFLICT", "VERSION_MISMATCH");
        assertThat(discarded.path("resolution").path("decision").asText()).isEqualTo("KEEP_SERVER");
        assertThat(cursor(scope)).isEqualTo(2);

        setStrategy(scope, "FIELD_LEVEL_MERGE");
        var merge = operation(scope, doc, "UPDATE", 0L, data(1).put("name", "key"));
        var merged = result(push(scope, merge), 0);
        assertApplied(merged, 2);
        assertThat(merged.path("resolution").path("decision").asText()).isEqualTo("APPLY_MERGED");
        assertThat(documents.findById(doc).orElseThrow().getData()).isEqualTo(data(2).put("name", "key"));
        assertThat(result(push(scope, merge), 0).path("replayed").asBoolean()).isTrue();
        assertThat(cursor(scope)).isEqualTo(3);
        for (String strategy : List.of("CLIENT_WINS", "LAST_WRITE_WINS")) {
            setStrategy(scope, strategy);
            var applied = result(push(scope, operation(scope, doc, "UPDATE", 0L, data((int) cursor(scope) + 2))), 0);
            assertThat(applied.path("resolution").path("decision").asText()).isEqualTo("APPLY_CLIENT");
        }
        assertThat(cursor(scope)).isEqualTo(5);
    }

    @Test
    void deleteConflictCanBeDismissedAndMissingHistoryRequiresReview() throws Exception {
        Scope scope = scope(account());
        UUID doc = seed(scope, 1);
        assertApplied(result(push(scope, operation(scope, doc, "UPDATE", 0L, data(2))), 0), 1);
        setStrategy(scope, "CLIENT_WINS");
        var delete = result(push(scope, operation(scope, doc, "DELETE", 0L, null)), 0);
        assertThat(delete.path("resolution").path("decision").asText()).isEqualTo("REQUIRE_MANUAL");
        String path = conflictPath(scope) + "/" + id(delete, "conflictId") + "/dismiss";
        for (int n = 0; n < 2; n++) {
            mvc.perform(post(path).header("Authorization", "Bearer " + scope.token()).contentType(APPLICATION_JSON)
                    .content("{\"reason\":\"Keep the latest revision\"}"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("DISMISSED"));
        }
        assertThat(documents.findById(doc).orElseThrow().isDeleted()).isFalse();
        setStrategy(scope, "FIELD_LEVEL_MERGE");
        jdbc.update("delete from change_log where project_id=? and document_id=? and version=0", scope.project(), doc);
        var unresolved = result(push(scope, operation(scope, doc, "UPDATE", 0L, data(4))), 0);
        assertError(unresolved, "CONFLICT", "BASE_SNAPSHOT_UNAVAILABLE");
        assertThat(unresolved.path("resolution").path("status").asText()).isEqualTo("PENDING");
        assertThat(cursor(scope)).isEqualTo(2);
    }

    @Test
    void concurrentManualResolutionsCommitExactlyOneDecision() throws Exception {
        Scope scope = scope(account());
        UUID doc = seed(scope, 1);
        assertApplied(result(push(scope, operation(scope, doc, "UPDATE", 0L, data(2))), 0), 1);
        var pending = result(push(scope, operation(scope, doc, "UPDATE", 0L, data(3))), 0);
        String path = conflictPath(scope) + "/" + id(pending, "conflictId");
        var first = json.createObjectNode().put("resolutionId", UUID.randomUUID().toString())
                .put("decision", "USE_CLIENT").put("expectedServerVersion", 1L);
        var second = first.deepCopy().put("resolutionId", UUID.randomUUID().toString());
        try (var pool = Executors.newFixedThreadPool(2)) {
            var a = pool.submit(() -> resolve(scope, path, first).andReturn().getResponse().getStatus());
            var b = pool.submit(() -> resolve(scope, path, second).andReturn().getResponse().getStatus());
            assertThat(List.of(a.get(15, TimeUnit.SECONDS), b.get(15, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(200, 409);
        }
        assertThat(cursor(scope)).isEqualTo(3);
        pull(scope, scope.device().toString(), "2", "1").andExpect(status().isOk())
                .andExpect(jsonPath("$.changes[0].snapshot.stock").value(3));
    }

    @Test
    void automaticallyResolvedConflictRollsBackWithItsAuditIfJournalFails() throws Exception {
        Scope scope = scope(account());
        UUID doc = seed(scope, 1);
        assertApplied(result(push(scope, operation(scope, doc, "UPDATE", 0L, data(2))), 0), 1);
        setStrategy(scope, "CLIENT_WINS");
        var mutation = operation(scope, doc, "UPDATE", 0L, data(3));
        jdbc.execute("alter table change_log add constraint test_conflict_journal check (document_id <> '"
                + doc + "' or version <> 2)");
        try {
            assertError(result(push(scope, mutation), 0), "FAILED", "INTERNAL_ERROR");
            assertThat(operations.existsById(id(mutation, "operationId"))).isFalse();
            assertThat(cursor(scope)).isEqualTo(2);
            assertThat(documents.findById(doc).orElseThrow().getVersion()).isOne();
        } finally {
            jdbc.execute("alter table change_log drop constraint test_conflict_journal");
        }
        assertApplied(result(push(scope, mutation), 0), 2);
        assertThat(cursor(scope)).isEqualTo(3);
    }

    private void setStrategy(Scope scope, String strategy) throws Exception {
        mvc.perform(patch("/api/v1/projects/" + scope.project() + "/collections/" + scope.collection()
                + "/conflict-strategy").header("Authorization", "Bearer " + scope.token()).contentType(APPLICATION_JSON)
                .content(json.createObjectNode().put("strategy", strategy).toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.conflictResolutionStrategy").value(strategy));
    }

    private String conflictPath(Scope scope) {
        return "/api/v1/projects/" + scope.project() + "/conflicts";
    }

    private ResultActions resolve(Scope scope, String path, JsonNode request) throws Exception {
        return mvc.perform(post(path + "/resolve").header("Authorization", "Bearer " + scope.token())
                .contentType(APPLICATION_JSON).content(json.writeValueAsBytes(request)));
    }

    private List<JsonNode> blockedPair(String gateSql, String query, Callable<JsonNode> firstWork,
            Callable<JsonNode> secondWork) throws Exception {
        try (var pool = Executors.newFixedThreadPool(2)) {
            Future<JsonNode> first;
            Future<JsonNode> second;
            try (var gate = source.getConnection(); var statement = gate.createStatement()) {
                gate.setAutoCommit(false);
                try {
                    statement.execute(gateSql);
                    first = pool.submit(firstWork);
                    second = pool.submit(secondWork);
                    await().atMost(20, TimeUnit.SECONDS).untilAsserted(() -> assertThat(jdbc.queryForObject("""
                            select count(*) from pg_stat_activity where datname = current_database()
                                and wait_event_type = 'Lock' and query like ?
                            """, Long.class, query)).isEqualTo(2));
                } finally {
                    gate.rollback();
                }
            }
            return List.of(first.get(20, TimeUnit.SECONDS), second.get(20, TimeUnit.SECONDS));
        }
    }

    private UUID seed(Scope scope, int value) throws Exception {
        UUID id = UUID.randomUUID();
        assertApplied(result(push(scope, operation(scope, id, "CREATE", null, data(value))), 0), 0);
        return id;
    }

    private ObjectNode operation(Scope scope, UUID document, String type, Long version, JsonNode data) {
        var op = json.createObjectNode().put("operationId", UUID.randomUUID().toString())
                .put("collectionId", scope.collection().toString()).put("documentId", document.toString())
                .put("type", type).put("baseVersion", version);
        return op.set("data", data);
    }

    private JsonNode push(Scope scope, JsonNode... entries) throws Exception {
        return read(send(scope, body(scope, entries)).andExpect(status().isOk()));
    }

    private ResultActions send(Scope scope, String body) throws Exception {
        var request = post("/api/v1/projects/" + scope.project() + "/sync/push")
                .contentType(APPLICATION_JSON).content(body);
        if (scope.token() != null) {
            request.header("Authorization", "Bearer " + scope.token());
        }
        return mvc.perform(request);
    }

    private String body(Scope scope, JsonNode... operations) throws Exception {
        return json.writeValueAsString(Map.of("deviceId", scope.device(), "operations", List.of(operations)));
    }

    private String account() throws Exception {
        String email = UUID.randomUUID() + "@example.invalid";
        String password = "push fixture passphrase";
        apiPost("/api/v1/auth/register", null, Map.of("name", "Tester", "email", email, "password", password), 201);
        return apiPost("/api/v1/auth/login", null, Map.of("email", email, "password", password), 200)
                .path("accessToken").asText();
    }

    private Scope scope(String token) throws Exception {
        UUID project = id(apiPost("/api/v1/projects", token, Map.of("name", "Push"), 201), "id");
        String url = "/api/v1/projects/" + project;
        UUID device = id(apiPost(url + "/devices", token, Map.of("name", "Scanner", "platform", "ANDROID"), 201), "id");
        UUID collection = id(apiPost(url + "/collections", token, Map.of("name", "products"), 201), "id");
        return new Scope(token, project, device, collection);
    }

    private JsonNode apiPost(String path, String token, Map<String, String> payload, int status) throws Exception {
        var request = post(path).contentType(APPLICATION_JSON).content(json.writeValueAsBytes(payload));
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        return read(mvc.perform(request).andExpect(status().is(status)));
    }

    private String sign(String token, String audience, long offset) {
        Instant now = Instant.now();
        var claims = JwtClaimsSet.builder().issuer("datasync-server").subject(decoder.decode(token).getSubject())
                .audience(List.of(audience)).id(UUID.randomUUID().toString()).claim("roles", List.of("USER"))
                .issuedAt(now.minusSeconds(120)).expiresAt(now.plusSeconds(offset)).build();
        return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
    }

    private void assertApplied(JsonNode result, long version) {
        assertThat(result.path("status").asText()).isEqualTo("APPLIED");
        assertThat(result.path("resultVersion").longValue()).isEqualTo(version);
        assertThat(result.has("errorCode")).isFalse();
    }

    private void assertError(JsonNode result, String status, String code) {
        assertThat(result.path("status").asText()).isEqualTo(status);
        assertThat(result.path("errorCode").asText()).isEqualTo(code);
        assertThat(result.has("resultVersion")).isFalse();
    }

    private JsonNode result(JsonNode response, int index) { return response.path("results").path(index); }

    private JsonNode read(ResultActions actions) throws Exception {
        return json.readTree(actions.andReturn().getResponse().getContentAsByteArray());
    }

    private ObjectNode data(int value) { return json.createObjectNode().put("stock", value); }

    private UUID id(JsonNode node, String field) { return UUID.fromString(node.path(field).asText()); }

    private com.datasync.sync.entity.SyncOperation storedOperation(JsonNode request) {
        return operations.findById(id(request, "operationId")).orElseThrow();
    }

    private record Scope(String token, UUID project, UUID device, UUID collection) {}
}
