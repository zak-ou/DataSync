package com.datasync.collection;

import com.datasync.collection.repository.SyncCollectionRepository;
import com.datasync.security.jwt.JwtService;
import com.datasync.support.PostgresTestConfiguration;
import com.datasync.user.enums.UserRole;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "datasync.security.jwt.secret=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=")
@AutoConfigureMockMvc
@Import(PostgresTestConfiguration.class)
class CollectionIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired SyncCollectionRepository collections;
    @Autowired JdbcTemplate jdbc;
    @Autowired JwtEncoder encoder;
    @Autowired JwtService jwtService;
    @Autowired DataSource dataSource;

    @Test
    void createsScopedCollectionsWithUniqueIdsAndUsesTheExistingTable() throws Exception {
        Account owner = account();
        UUID project = project(owner);
        UUID other = project(owner);
        var tablesBefore = tables();
        String path = path(project);
        var created = request(post(path), owner.token(), named("products"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.projectId").value(project.toString()))
                .andExpect(jsonPath("$.documents").doesNotExist()).andExpect(jsonPath("$.project").doesNotExist())
                .andReturn();
        JsonNode collection = json.readTree(created.getResponse().getContentAsByteArray());
        UUID id = UUID.fromString(collection.path("id").asText());
        assertThat(created.getResponse().getHeader("Location")).isEqualTo(path + "/" + id);
        assertThat(collections.findByIdAndProjectId(id, project).orElseThrow().getName()).isEqualTo("products");
        request(get(path + "/" + id), owner.token(), null).andExpect(status().isOk())
                .andExpect(content().json(collection.toString()));

        request(post(path), owner.token(), named("products")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("A collection with this name already exists in the project"));
        assertThat(collections.findAllByProjectId(project, org.springframework.data.domain.PageRequest.of(0, 20))
                .getTotalElements()).isOne();
        assertThat(create(other, owner, "products")).isNotEqualTo(id.toString());
        for (String valid : List.of("tasks", "machine_logs", "products_v2", "a", "a".repeat(100))) {
            create(project, owner, valid);
        }
        assertThat(tables()).isEqualTo(tablesBefore);
    }

    @Test
    void concurrentRequestsCommitOneRowAndReturnOneConflict() throws Exception {
        Account owner = account();
        UUID project = project(owner);
        String payload = named("products");
        var barrier = new CyclicBarrier(2);
        try (var pool = Executors.newFixedThreadPool(2)) {
            Callable<Integer> create = () -> {
                barrier.await(10, TimeUnit.SECONDS);
                return request(post(path(project)), owner.token(), payload).andReturn().getResponse().getStatus();
            };
            java.util.concurrent.Future<Integer> first;
            java.util.concurrent.Future<Integer> second;
            try (var gate = dataSource.getConnection(); var statement = gate.createStatement()) {
                gate.setAutoCommit(false);
                try {
                    // Let both requests pass the existence check before allowing either insert.
                    statement.execute("LOCK TABLE collections IN SHARE MODE");
                    first = pool.submit(create);
                    second = pool.submit(create);
                    await().atMost(15, TimeUnit.SECONDS).untilAsserted(() -> assertThat(jdbc.queryForObject("""
                            select count(*) from pg_locks
                            where relation = 'collections'::regclass
                                and mode = 'RowExclusiveLock' and not granted
                            """, Long.class)).isEqualTo(2L));
                } finally {
                    gate.rollback();
                }
            }
            assertThat(List.of(first.get(20, TimeUnit.SECONDS), second.get(20, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(201, 409);
        }
        assertThat(jdbc.queryForObject("select count(*) from collections where project_id = ? and name = ?",
                Long.class, project, "products")).isOne();
    }

    @Test
    void pagesOnlyCollectionsInTheProjectWithStableTies() throws Exception {
        Account owner = account();
        UUID project = project(owner);
        UUID other = project(owner);
        var ids = new ArrayList<String>();
        for (String name : List.of("products", "customers", "orders")) {
            ids.add(create(project, owner, name));
        }
        create(other, owner, "products");
        create(other, owner, "customers");
        jdbc.update("update collections set created_at = TIMESTAMPTZ '2026-01-01 00:00:00Z' where project_id = ?", project);
        ids.sort(Comparator.reverseOrder());
        request(get(path(project)).param("size", "2"), owner.token(), null).andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.content[0].id").value(ids.get(0)))
                .andExpect(jsonPath("$.content[1].id").value(ids.get(1)))
                .andExpect(jsonPath("$.totalElements").value(3)).andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.hasNext").value(true)).andExpect(jsonPath("$.hasPrevious").value(false));
        request(get(path(project)).param("size", "2").param("page", "1"), owner.token(), null)
                .andExpect(jsonPath("$.content[0].id").value(ids.get(2))).andExpect(jsonPath("$.hasPrevious").value(true));
        request(get(path(project)).param("size", "2").param("page", "2"), owner.token(), null)
                .andExpect(jsonPath("$.content").isEmpty());
        request(get(path(project)).param("size", "100"), owner.token(), null).andExpect(status().isOk());
        request(get(path(project)), owner.token(), null).andExpect(jsonPath("$.size").value(20));
    }

    @Test
    void hidesForeignProjectsAndWrongCollectionPairsIncludingForAdmin() throws Exception {
        Account owner = account();
        Account foreign = account();
        UUID project = project(owner);
        UUID sameOwner = project(owner);
        String id = create(project, owner, "products");
        for (String token : List.of(foreign.token(), jwtService.issue(foreign.id(), UserRole.ADMIN))) {
            request(post(path(project)), token, named("foreign")).andExpect(status().isNotFound());
            request(get(path(project)), token, null).andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.totalElements").doesNotExist());
            request(get(path(project) + "/" + id), token, null).andExpect(status().isNotFound());
        }
        assertThat(collections.existsByProjectIdAndName(project, "foreign")).isFalse();
        String wrong = path(sameOwner) + "/" + id;
        request(get(wrong), owner.token(), null).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Collection not found"));
        request(get(path(sameOwner) + "/" + UUID.randomUUID()), owner.token(), null)
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.detail").value("Collection not found"));
        String item = path(project) + "/" + id;
        request(delete(item), owner.token(), null).andExpect(status().isForbidden());
        request(patch(item), owner.token(), named("rename")).andExpect(status().isForbidden());
        request(post(item + "/documents"), owner.token(), "{}").andExpect(status().isForbidden());
    }

    @Test
    void rejectsInvalidNamesUnknownFieldsAndInvalidParameters() throws Exception {
        Account owner = account();
        UUID project = project(owner);
        String path = path(project);
        for (String invalid : List.of("Products", "PRODUCTS", "product items", "123products", "products/items",
                "products-items", "", "  ", " products", "products ", "products\n", "a".repeat(101))) {
            request(post(path), owner.token(), named(invalid)).andExpect(status().isBadRequest());
        }
        for (String invalid : List.of("{}", "{", "{\"name\":null}", "{\"name\":4}")) {
            request(post(path), owner.token(), invalid).andExpect(status().isBadRequest());
        }
        for (String field : List.of("id", "projectId", "ownerId", "createdAt", "updatedAt", "documents", "config")) {
            String payload = json.writeValueAsString(Map.of("name", "valid", field, "unexpected"));
            request(post(path), owner.token(), payload).andExpect(status().isBadRequest());
        }
        request(get(path + "/invalid"), owner.token(), null).andExpect(status().isBadRequest());
        request(get("/api/v1/projects/invalid/collections"), owner.token(), null).andExpect(status().isBadRequest());
        for (String size : List.of("0", "101", "text")) {
            request(get(path).param("size", size), owner.token(), null).andExpect(status().isBadRequest());
        }
        request(get(path).param("page", "-1"), owner.token(), null).andExpect(status().isBadRequest());
        assertThat(jdbc.queryForObject("select count(*) from collections where project_id = ?", Long.class, project))
                .isZero();
    }

    @Test
    void requiresValidBearerOnAllRoutes() throws Exception {
        Account owner = account();
        UUID project = project(owner);
        String path = path(project);
        request(post(path), null, named("products")).andExpect(status().isUnauthorized());
        assertThat(collections.existsByProjectIdAndName(project, "products")).isFalse();
        String item = path + "/" + create(project, owner, "products");
        request(get(path), null, null).andExpect(status().isUnauthorized());
        request(get(item), null, null).andExpect(status().isUnauthorized());
        String token = owner.token();
        int signature = token.lastIndexOf('.') + 1;
        String invalidSignature = token.substring(0, signature) + (token.charAt(signature) == 'A' ? "B" : "A")
                + token.substring(signature + 1);
        for (String invalid : List.of(invalidSignature, sign(owner.id(), "datasync-platform", -60),
                sign(owner.id(), "wrong-audience", 60))) {
            request(get(item), invalid, null).andExpect(status().isUnauthorized());
        }
    }

    private List<String> tables() {
        return jdbc.queryForList("select tablename from pg_tables where schemaname = 'public' order by tablename",
                String.class);
    }

    private String path(UUID projectId) {
        return "/api/v1/projects/" + projectId + "/collections";
    }

    private String named(String name) throws Exception {
        return json.writeValueAsString(Map.of("name", name));
    }

    private Account account() throws Exception {
        String email = UUID.randomUUID() + "@example.invalid";
        String password = "collection fixture passphrase";
        JsonNode profile = read(request(post("/api/v1/auth/register"), null,
                json.writeValueAsString(Map.of("name", "Tester", "email", email, "password", password)))
                .andExpect(status().isCreated()));
        JsonNode login = read(request(post("/api/v1/auth/login"), null,
                json.writeValueAsString(Map.of("email", email, "password", password))).andExpect(status().isOk()));
        return new Account(UUID.fromString(profile.path("id").asText()), login.path("accessToken").asText());
    }

    private UUID project(Account user) throws Exception {
        return UUID.fromString(read(request(post("/api/v1/projects"), user.token(), named("Inventory"))
                .andExpect(status().isCreated())).path("id").asText());
    }

    private String create(UUID project, Account user, String name) throws Exception {
        return read(request(post(path(project)), user.token(), named(name)).andExpect(status().isCreated()))
                .path("id").asText();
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

    private String sign(UUID id, String audience, long expiryOffset) {
        Instant now = Instant.now();
        var claims = JwtClaimsSet.builder().issuer("datasync-server").subject(id.toString()).audience(List.of(audience))
                .id(UUID.randomUUID().toString()).claim("roles", List.of("USER"))
                .issuedAt(now.minusSeconds(120)).expiresAt(now.plusSeconds(expiryOffset)).build();
        return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
    }

    private record Account(UUID id, String token) {}
}
