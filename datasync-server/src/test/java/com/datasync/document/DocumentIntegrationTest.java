package com.datasync.document;

import com.datasync.document.exception.DocumentAlreadyExistsException;
import com.datasync.document.exception.DocumentDeletedException;
import com.datasync.document.exception.DocumentVersionMismatchException;
import com.datasync.document.repository.DocumentRepository;
import com.datasync.document.service.DocumentMutationService;
import com.datasync.support.PostgresTestConfiguration;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.*;
import static org.awaitility.Awaitility.await;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "datasync.security.jwt.secret=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=")
@AutoConfigureMockMvc
@Import(PostgresTestConfiguration.class)
class DocumentIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired DocumentRepository documents;
    @Autowired DocumentMutationService mutations;
    @Autowired JdbcTemplate jdbc;
    @Autowired DataSource dataSource;
    @Autowired PlatformTransactionManager transactions;
    @Autowired JwtDecoder decoder;
    @Autowired JwtEncoder encoder;

    @Test
    void keepsClientUuidJsonbPrecisionAndSeparateMetadata() throws Exception {
        Scope scope = scope(account(), "products");
        UUID id = UUID.randomUUID();
        var data = json.createObjectNode().put("version", 99).put("deleted", true).put("name", "Clavier")
                .put("precise", new BigDecimal("19.123456789012345678901"));
        data.putObject("meta").putArray("values").add(42).add(false).addNull();
        var created = as(scope, () -> mutations.create(scope.project(), scope.collection(), id, data));
        assertThat(created.getId()).isEqualTo(id);
        assertThat(created.getVersion()).isZero();
        data.put("name", "Changed outside transaction");
        var stored = documents.findById(id).orElseThrow();
        assertThat(stored.getData().path("precise").decimalValue())
                .isEqualByComparingTo("19.123456789012345678901");
        assertThat(stored.getData().path("name").asText()).isEqualTo("Clavier");
        assertThat(stored.getData().path("meta").path("values").get(2).isNull()).isTrue();
        assertThat(jdbc.queryForObject("select pg_typeof(data)::text from documents where id = ?", String.class, id))
                .isEqualTo("jsonb");
        request(get(path(scope) + "/" + id), scope.token(), null).andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(0)).andExpect(jsonPath("$.deleted").value(false))
                .andExpect(jsonPath("$.data.version").value(99)).andExpect(jsonPath("$.data.deleted").value(true));
        seed(scope, json.createObjectNode().put("title", "Inspect"));
        assertThatThrownBy(() -> jdbc.update("""
                insert into documents(id,collection_id,data,created_at,updated_at)
                values (?, ?, '[]'::jsonb, now(), now())
                """, UUID.randomUUID(), scope.collection())).hasStackTraceContaining("ck_documents_data_object");
    }

    @Test
    void rejectsDuplicateAcrossProjectsAndKeepsTheOriginal() throws Exception {
        Scope original = scope(account(), "products");
        Scope other = scope(account(), "products");
        UUID id = seed(original, stock(8));
        assertThatThrownBy(() -> as(other, () -> mutations.create(other.project(), other.collection(), id, stock(9))))
                .isInstanceOf(DocumentAlreadyExistsException.class).hasMessage("Document identifier already used");
        assertThat(jdbc.queryForObject("select count(*) from documents where id = ?", Long.class, id)).isOne();
        assertThat(documents.findById(id).orElseThrow().getData()).isEqualTo(stock(8));
    }

    @Test
    void letsTheDatabaseArbitrateConcurrentCreates() throws Exception {
        Scope scope = scope(account(), "products");
        UUID id = UUID.randomUUID();
        Callable<String> create = () -> {
            try {
                as(scope, () -> mutations.create(scope.project(), scope.collection(), id, stock(8)));
                return "created";
            } catch (DocumentAlreadyExistsException ex) {
                return "duplicate";
            }
        };
        try (var pool = Executors.newFixedThreadPool(2)) {
            java.util.concurrent.Future<String> first;
            java.util.concurrent.Future<String> second;
            try (var gate = dataSource.getConnection(); var statement = gate.createStatement()) {
                gate.setAutoCommit(false);
                try {
                    statement.execute("LOCK TABLE documents IN SHARE MODE");
                    first = pool.submit(create);
                    second = pool.submit(create);
                    await().atMost(15, TimeUnit.SECONDS).untilAsserted(() -> assertThat(jdbc.queryForObject("""
                            select count(*) from pg_locks where relation = 'documents'::regclass
                            and mode = 'RowExclusiveLock' and not granted
                            """, Long.class)).isEqualTo(2L));
                } finally {
                    gate.rollback();
                }
            }
            assertThat(List.of(first.get(20, TimeUnit.SECONDS), second.get(20, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder("created", "duplicate");
        }
        assertThat(jdbc.queryForObject("select count(*) from documents where id = ?", Long.class, id)).isOne();
    }

    @Test
    void replacesEntireDataAndPreservesVersionOnAnIdenticalReplacement() throws Exception {
        Scope scope = scope(account(), "products");
        UUID id = seed(scope, stock(8).put("obsolete", true));
        var replaced = as(scope, () -> mutations.replace(scope.project(), scope.collection(), id, 0L, stock(9)));
        assertThat(replaced.getId()).isEqualTo(id);
        assertThat(replaced.getVersion()).isOne();
        assertThat(replaced.getData().has("obsolete")).isFalse();
        var unchanged = as(scope, () -> mutations.replace(scope.project(), scope.collection(), id, 1L,
                json.createObjectNode().put("stock", new BigDecimal("9.00"))));
        assertThat(unchanged.getVersion()).isOne();
        assertThatThrownBy(() -> as(scope, () -> mutations.replace(scope.project(), scope.collection(), id, 0L, stock(7))))
                .isInstanceOf(DocumentVersionMismatchException.class);
        assertThat(documents.findById(id).orElseThrow().getData()).isEqualTo(stock(9));
    }

    @Test
    void rejectsAStaleWriterThatReadBeforeTheFirstTransactionCommitted() throws Exception {
        Scope scope = scope(account(), "products");
        UUID id = seed(scope, stock(8));
        var read = new CountDownLatch(1);
        var committed = new CountDownLatch(1);
        var tx = new TransactionTemplate(transactions);
        try (var pool = Executors.newSingleThreadExecutor()) {
            var stale = pool.submit(() -> as(scope, () -> tx.execute(status -> {
                assertThat(documents.findById(id).orElseThrow().getVersion()).isZero();
                read.countDown();
                awaitSignal(committed);
                return mutations.replace(scope.project(), scope.collection(), id, 0L, stock(7));
            })));
            try {
                awaitSignal(read);
                assertThat(as(scope, () -> mutations.replace(scope.project(), scope.collection(), id, 0L, stock(9)))
                        .getVersion()).isOne();
            } finally {
                committed.countDown();
            }
            assertThatThrownBy(() -> stale.get(15, TimeUnit.SECONDS))
                    .hasCauseInstanceOf(DocumentVersionMismatchException.class)
                    .hasRootCauseInstanceOf(org.hibernate.StaleObjectStateException.class);
        }
        var stored = documents.findById(id).orElseThrow();
        assertThat(stored.getVersion()).isOne();
        assertThat(stored.getData()).isEqualTo(stock(9));
    }

    @Test
    void tombstonesStayStoredButDisappearFromReadsAndRejectMutations() throws Exception {
        Scope scope = scope(account(), "products");
        UUID id = seed(scope, stock(8));
        var deleted = as(scope, () -> mutations.softDelete(scope.project(), scope.collection(), id, 0L));
        assertThat(deleted.getVersion()).isOne();
        assertThat(deleted.isDeleted()).isTrue();
        assertThat(documents.findById(id).orElseThrow().getData()).isEqualTo(stock(8));
        request(get(path(scope) + "/" + id), scope.token(), null).andExpect(status().isNotFound());
        request(get(path(scope)), scope.token(), null).andExpect(jsonPath("$.totalElements").value(0));
        assertThatThrownBy(() -> as(scope, () -> mutations.replace(scope.project(), scope.collection(), id, 1L, stock(7))))
                .isInstanceOf(DocumentDeletedException.class);
        assertThatThrownBy(() -> as(scope, () -> mutations.softDelete(scope.project(), scope.collection(), id, 1L)))
                .isInstanceOf(DocumentDeletedException.class);
        assertThatThrownBy(() -> as(scope, () -> mutations.create(scope.project(), scope.collection(), id, stock(7))))
                .isInstanceOf(DocumentAlreadyExistsException.class);
    }

    @Test
    void allowsContainingTransactionToRollBackAFlushedMutation() throws Exception {
        Scope scope = scope(account(), "products");
        UUID id = seed(scope, stock(8));
        var tx = new TransactionTemplate(transactions);
        as(scope, () -> tx.execute(status -> {
            mutations.replace(scope.project(), scope.collection(), id, 0L, stock(9));
            status.setRollbackOnly();
            return null;
        }));
        var stored = documents.findById(id).orElseThrow();
        assertThat(stored.getVersion()).isZero();
        assertThat(stored.getData()).isEqualTo(stock(8));
    }

    @Test
    void scopesPagesAndCountsAndExcludesTombstones() throws Exception {
        Scope scope = scope(account(), "products");
        var ids = new ArrayList<String>();
        for (int i = 0; i < 3; i++) {
            ids.add(seed(scope, stock(i)).toString());
        }
        UUID deleted = seed(scope, stock(4));
        as(scope, () -> mutations.softDelete(scope.project(), scope.collection(), deleted, 0L));
        jdbc.update("update documents set created_at = TIMESTAMPTZ '2026-01-01 00:00:00Z' where collection_id = ?",
                scope.collection());
        ids.sort(Comparator.reverseOrder());
        request(get(path(scope)).param("size", "2"), scope.token(), null).andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.content[0].id").value(ids.get(0)))
                .andExpect(jsonPath("$.content[1].id").value(ids.get(1)))
                .andExpect(jsonPath("$.totalElements").value(3)).andExpect(jsonPath("$.hasNext").value(true));
        request(get(path(scope)).param("size", "2").param("page", "1"), scope.token(), null)
                .andExpect(jsonPath("$.content[0].id").value(ids.get(2))).andExpect(jsonPath("$.hasPrevious").value(true));
        request(get(path(scope)).param("page", "2"), scope.token(), null).andExpect(jsonPath("$.content").isEmpty());
        request(get(path(scope)).param("size", "50"), scope.token(), null).andExpect(status().isOk());
        request(get(path(scope)).param("size", "51"), scope.token(), null).andExpect(status().isBadRequest());
        request(get(path(scope)).param("page", "-1"), scope.token(), null).andExpect(status().isBadRequest());
    }

    @Test
    void enforcesOwnerProjectAndCollectionAndKeepsWritesClosed() throws Exception {
        String owner = account();
        Scope scope = scope(owner, "products");
        UUID id = seed(scope, stock(8));
        UUID anotherCollection = createCollection(owner, scope.project(), "orders");
        Scope anotherProject = scope(owner, "products");
        Scope foreign = scope(account(), "products");
        String item = path(scope) + "/" + id;
        request(get(item), foreign.token(), null).andExpect(status().isNotFound());
        request(get(path(scope)), foreign.token(), null).andExpect(status().isNotFound());
        request(get(item), sign(decoder.decode(foreign.token()).getSubject(), "datasync-platform", 60, "ADMIN"), null)
                .andExpect(status().isNotFound());
        request(get(path(anotherProject) + "/" + id), owner, null).andExpect(status().isNotFound());
        request(get(path(new Scope(owner, scope.project(), anotherCollection)) + "/" + id), owner, null)
                .andExpect(status().isNotFound());
        request(get(path(new Scope(owner, anotherProject.project(), scope.collection()))), owner, null)
                .andExpect(status().isNotFound());
        request(get(path(scope) + "/invalid"), owner, null).andExpect(status().isBadRequest());
        request(post(path(scope)), owner, "{}").andExpect(status().isForbidden());
        request(put(item), owner, "{}").andExpect(status().isForbidden());
        request(patch(item), owner, "{}").andExpect(status().isForbidden());
        request(delete(item), owner, null).andExpect(status().isForbidden());
    }

    @Test
    void rejectsMissingExpiredModifiedAndWrongAudienceTokens() throws Exception {
        Scope scope = scope(account(), "products");
        String item = path(scope) + "/" + seed(scope, stock(8));
        request(get(path(scope)), null, null).andExpect(status().isUnauthorized());
        request(get(item), null, null).andExpect(status().isUnauthorized());
        String token = scope.token();
        int signature = token.lastIndexOf('.') + 1;
        String invalidSignature = token.substring(0, signature) + (token.charAt(signature) == 'A' ? "B" : "A")
                + token.substring(signature + 1);
        String subject = decoder.decode(token).getSubject();
        for (String invalid : List.of(invalidSignature, sign(subject, "datasync-platform", -60, "USER"),
                sign(subject, "wrong-audience", 60, "USER"))) {
            request(get(item), invalid, null).andExpect(status().isUnauthorized());
        }
    }

    private UUID seed(Scope scope, JsonNode data) {
        UUID id = UUID.randomUUID();
        as(scope, () -> mutations.create(scope.project(), scope.collection(), id, data));
        return id;
    }

    private com.fasterxml.jackson.databind.node.ObjectNode stock(int value) {
        return json.createObjectNode().put("stock", value);
    }

    private <T> T as(Scope scope, java.util.function.Supplier<T> action) {
        var previous = SecurityContextHolder.getContext();
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(new JwtAuthenticationToken(decoder.decode(scope.token()), List.of()));
        SecurityContextHolder.setContext(context);
        try {
            return action.get();
        } finally {
            SecurityContextHolder.setContext(previous);
        }
    }

    private void awaitSignal(CountDownLatch signal) {
        try {
            assertThat(signal.await(15, TimeUnit.SECONDS)).isTrue();
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(ex);
        }
    }

    private String account() throws Exception {
        String email = UUID.randomUUID() + "@example.invalid";
        String password = "document fixture passphrase";
        request(post("/api/v1/auth/register"), null,
                json.writeValueAsString(Map.of("name", "Tester", "email", email, "password", password)))
                .andExpect(status().isCreated());
        return read(request(post("/api/v1/auth/login"), null,
                json.writeValueAsString(Map.of("email", email, "password", password))).andExpect(status().isOk()))
                .path("accessToken").asText();
    }

    private Scope scope(String token, String name) throws Exception {
        UUID project = UUID.fromString(read(request(post("/api/v1/projects"), token, "{\"name\":\"Inventory\"}")
                .andExpect(status().isCreated())).path("id").asText());
        return new Scope(token, project, createCollection(token, project, name));
    }

    private UUID createCollection(String token, UUID project, String name) throws Exception {
        return UUID.fromString(read(request(post("/api/v1/projects/" + project + "/collections"), token,
                json.writeValueAsString(Map.of("name", name))).andExpect(status().isCreated())).path("id").asText());
    }

    private String path(Scope scope) {
        return "/api/v1/projects/" + scope.project() + "/collections/" + scope.collection() + "/documents";
    }

    private JsonNode read(ResultActions actions) throws Exception {
        return json.readTree(actions.andReturn().getResponse().getContentAsByteArray());
    }

    private ResultActions request(MockHttpServletRequestBuilder builder, String token, String body) throws Exception {
        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        }
        if (body != null) {
            builder.contentType(APPLICATION_JSON).content(body);
        }
        return mvc.perform(builder);
    }

    private String sign(String subject, String audience, long expiryOffset, String role) {
        Instant now = Instant.now();
        var claims = JwtClaimsSet.builder().issuer("datasync-server").subject(subject).audience(List.of(audience))
                .id(UUID.randomUUID().toString()).claim("roles", List.of(role))
                .issuedAt(now.minusSeconds(120)).expiresAt(now.plusSeconds(expiryOffset)).build();
        return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
    }

    private record Scope(String token, UUID project, UUID collection) {}
}
