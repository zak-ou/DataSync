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
        assertThat(changes.count()).isEqualTo(journalSize);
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
                "REJECTED", "DOCUMENT_DELETED");
    }

    @Test
    void rejectsSequentialDuplicatesAndAdditionalMutationsForTheSameDocument() throws Exception {
        Scope scope = scope(account());
        UUID doc = UUID.randomUUID();
        var create = operation(scope, doc, "CREATE", null, data(1));
        var update = operation(scope, doc, "UPDATE", 0L, data(2));
        var response = push(scope, create, update);
        assertApplied(result(response, 0), 0);
        assertError(result(response, 1), "REJECTED", "REPEATED_DOCUMENT");
        assertError(result(push(scope, create), 0), "REJECTED", "DUPLICATE_OPERATION");
        Scope other = scope(account());
        var reuse = operation(other, UUID.randomUUID(), "CREATE", null, data(4));
        reuse.set("operationId", create.get("operationId"));
        JsonNode duplicated = result(push(other, reuse), 0);
        assertError(duplicated, "REJECTED", "DUPLICATE_OPERATION");
        assertThat(duplicated.has("currentVersion")).isFalse();
        assertThat(documents.existsById(id(reuse, "documentId"))).isFalse();
        assertThat(documents.findById(doc).orElseThrow().getVersion()).isZero();
    }

    @Test
    void databasePrimaryKeyStopsTwoSimultaneousReservations() throws Exception {
        Scope scope = scope(account());
        var create = operation(scope, UUID.randomUUID(), "CREATE", null, data(1));
        List<JsonNode> results = blockedPair("LOCK TABLE sync_operations IN SHARE MODE",
                "insert into sync_operations%", () -> result(push(scope, create), 0), () -> result(push(scope, create), 0));
        assertThat(results.stream().map(result -> result.path("status").asText()))
                .containsExactlyInAnyOrder("APPLIED", "REJECTED");
        assertThat(results.stream().filter(result -> result.has("errorCode"))
                .map(result -> result.path("errorCode").asText())).containsExactly("DUPLICATE_OPERATION");
        assertThat(documents.findById(id(create, "documentId")).orElseThrow().getVersion()).isZero();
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
        jdbc.execute("alter table sync_operations add constraint test_push_fail_completion check (id <> '"
                + id(broken, "operationId") + "' or status <> 'APPLIED')");
        try {
            var response = push(scope, first, broken, last);
            assertApplied(result(response, 0), 0);
            assertError(result(response, 1), "FAILED", "INTERNAL_ERROR");
            assertThat(result(response, 1).path("retryable").asBoolean()).isTrue();
            assertApplied(result(response, 2), 0);
            assertThat(operations.existsById(id(broken, "operationId"))).isFalse();
            assertThat(documents.existsById(id(broken, "documentId"))).isFalse();
            assertThat(documents.existsById(id(first, "documentId"))).isTrue();
            assertThat(documents.existsById(id(last, "documentId"))).isTrue();
        } finally {
            jdbc.execute("alter table sync_operations drop constraint test_push_fail_completion");
        }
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
    void checksJwtAndLeavesPullClosed() throws Exception {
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
                .header("Authorization", "Bearer " + token)).andExpect(status().isForbidden());
        assertThat(documents.existsById(id(create, "documentId"))).isFalse();
    }

    @Test
    void enforcesEnvelopeBodyDocumentAndParserLimits() throws Exception {
        Scope scope = scope(account());
        send(scope, "{").andExpect(status().isBadRequest());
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
