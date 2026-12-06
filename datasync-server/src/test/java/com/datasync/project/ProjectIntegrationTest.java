package com.datasync.project;

import com.datasync.project.repository.ProjectRepository;
import com.datasync.security.jwt.JwtService;
import com.datasync.support.PostgresTestConfiguration;
import com.datasync.user.enums.UserRole;
import com.datasync.user.repository.UserRepository;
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
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "datasync.security.jwt.secret=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=")
@AutoConfigureMockMvc
@Import(PostgresTestConfiguration.class)
class ProjectIntegrationTest {
    private static final String PATH = "/api/v1/projects";
    private static final String PASSWORD = "project fixture phrase";
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired ProjectRepository projects;
    @Autowired UserRepository users;
    @Autowired JdbcTemplate jdbc;
    @Autowired JwtEncoder encoder;
    @Autowired JwtService tokens;

    @Test
    void createsProjectWithServerIdentityAndReadsPersistedAudit() throws Exception {
        Account owner = account();
        UUID submitted = UUID.randomUUID();
        var result = request(post(PATH), owner, json.writeValueAsString(Map.of("name", "  Inventory  ",
                "ownerId", submitted, "id", submitted, "createdAt", "2000-01-01T00:00:00Z")))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.ownerId").value(owner.id().toString()))
                .andExpect(jsonPath("$.name").value("Inventory")).andExpect(jsonPath("$.owner").doesNotExist())
                .andReturn();
        JsonNode project = json.readTree(result.getResponse().getContentAsByteArray());
        UUID id = UUID.fromString(project.path("id").asText());
        assertThat(id).isNotEqualTo(submitted);
        assertThat(result.getResponse().getHeader("Location")).isEqualTo(PATH + "/" + id);
        assertThat(projects.findByIdAndOwnerId(id, owner.id())).isPresent();
        request(get(PATH + "/" + id), owner, null).andExpect(status().isOk())
                .andExpect(content().json(project.toString()));
    }

    @Test
    void scopesRowsAndCountsAndUsesDeterministicPagination() throws Exception {
        Account owner = account();
        Account other = account();
        List<String> ids = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            ids.add(create(owner, "Repeated name"));
        }
        create(other, "Foreign");
        create(other, "Also foreign");
        jdbc.update("update projects set created_at = TIMESTAMPTZ '2026-01-01 00:00:00Z' where owner_id = ?",
                owner.id());
        ids.sort(Comparator.reverseOrder());
        request(get(PATH).param("size", "2"), owner, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.content[0].id").value(ids.get(0)))
                .andExpect(jsonPath("$.content[1].id").value(ids.get(1)))
                .andExpect(jsonPath("$.totalElements").value(3)).andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.hasNext").value(true)).andExpect(jsonPath("$.hasPrevious").value(false));
        request(get(PATH).param("size", "2").param("page", "1"), owner, null)
                .andExpect(jsonPath("$.content[0].id").value(ids.get(2)))
                .andExpect(jsonPath("$.hasPrevious").value(true)).andExpect(jsonPath("$.hasNext").value(false));
        request(get(PATH).param("size", "2").param("page", "2"), owner, null)
                .andExpect(jsonPath("$.content").isEmpty());
        request(get(PATH).param("size", "100"), owner, null).andExpect(status().isOk());
        request(get(PATH), owner, null).andExpect(jsonPath("$.size").value(20));
    }

    @Test
    void hidesForeignProjectFromUserAndAdminAndRejectsUnsupportedRoutes() throws Exception {
        Account owner = account();
        Account outsider = account();
        String route = PATH + "/" + create(owner, "Private");
        String missing = PATH + "/" + UUID.randomUUID();
        for (Account caller : List.of(outsider, new Account(outsider.id(), tokens.issue(outsider.id(), UserRole.ADMIN)))) {
            JsonNode hidden = problem(request(get(route), caller, null));
            JsonNode absent = problem(request(get(missing), caller, null));
            assertThat(hidden.path("detail")).isEqualTo(absent.path("detail"));
            request(patch(route), caller, "{\"name\":\"Changed\"}").andExpect(status().isNotFound());
        }
        request(get(route), owner, null).andExpect(jsonPath("$.name").value("Private"));
        request(delete(route), owner, null).andExpect(status().isForbidden());
        request(get(route + "/collections/" + UUID.randomUUID() + "/documents/" + UUID.randomUUID() + "/changes"), owner, null)
                .andExpect(status().isForbidden());
    }

    @Test
    void patchesOnlyPresentFieldsAndClearsDescription() throws Exception {
        Account owner = account();
        String route = PATH + "/" + create(owner, "Original");
        request(patch(route), owner, "{\"description\":\"Offline\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Original"));
        var result = request(patch(route), owner, "{\"name\":\" New \"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("New")).andExpect(jsonPath("$.description").value("Offline"))
                .andReturn();
        request(get(route), owner, null).andExpect(content().json(result.getResponse().getContentAsString()));
        request(patch(route), owner, "{\"description\":null}").andExpect(status().isOk());
        var stored = projects.findByIdAndOwnerId(UUID.fromString(route.substring(PATH.length() + 1)), owner.id())
                .orElseThrow();
        assertThat(stored.getName()).isEqualTo("New");
        assertThat(stored.getDescription()).isNull();
    }

    @Test
    void rejectsMalformedFieldsAndInvalidParameters() throws Exception {
        Account owner = account();
        String route = PATH + "/" + create(owner, "Original");
        for (String invalid : List.of("{}", "{\"name\":\"\"}", "{\"name\":\"  \"}", "{",
                json.writeValueAsString(Map.of("name", "a".repeat(101))),
                json.writeValueAsString(Map.of("name", "Valid", "description", "a".repeat(501))))) {
            request(post(PATH), owner, invalid).andExpect(status().isBadRequest());
        }
        for (String invalid : List.of("{}", "{\"name\":null}", "{\"name\":\" \"}", "{\"id\":null}",
                "{\"ownerId\":null}", "{\"createdAt\":null}", "{\"updatedAt\":null}",
                "{\"descriptionPresent\":true}", "{\"name\":42}",
                json.writeValueAsString(Map.of("description", "a".repeat(501))))) {
            request(patch(route), owner, invalid).andExpect(status().isBadRequest());
        }
        request(get(PATH + "/not-a-uuid"), owner, null).andExpect(status().isBadRequest());
        for (String size : List.of("0", "101", "text")) {
            request(get(PATH).param("size", size), owner, null).andExpect(status().isBadRequest());
        }
        request(get(PATH).param("page", "-1"), owner, null).andExpect(status().isBadRequest());
    }

    @Test
    void requiresValidTokensAndRejectsRemovedAccounts() throws Exception {
        long initial = projects.count();
        mvc.perform(post(PATH).contentType(APPLICATION_JSON).content("{\"name\":\"Private\"}"))
                .andExpect(status().isUnauthorized());
        assertThat(projects.count()).isEqualTo(initial);
        Account owner = account();
        String good = owner.token();
        int signature = good.lastIndexOf('.') + 1;
        String invalidSignature = good.substring(0, signature) + (good.charAt(signature) == 'A' ? "B" : "A")
                + good.substring(signature + 1);
        for (String invalid : List.of(invalidSignature, sign(owner.id(), "datasync-platform", -60),
                sign(owner.id(), "other-audience", 60))) {
            request(get(PATH), new Account(owner.id(), invalid), null).andExpect(status().isUnauthorized());
        }
        String id = create(owner, "Owned");
        mvc.perform(get(PATH)).andExpect(status().isUnauthorized());
        mvc.perform(get(PATH + "/" + id)).andExpect(status().isUnauthorized());
        mvc.perform(patch(PATH + "/" + id).contentType(APPLICATION_JSON).content("{\"name\":\"Change\"}"))
                .andExpect(status().isUnauthorized());
        Account removed = account();
        users.deleteById(removed.id());
        request(get(PATH), removed, null).andExpect(status().isUnauthorized());
    }

    @Test
    void concurrentPatchesToDifferentFieldsBothPersist() throws Exception {
        Account owner = account();
        String route = PATH + "/" + create(owner, "Original");
        var barrier = new CyclicBarrier(2);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var name = pool.submit(concurrentPatch(barrier, owner, route, "{\"name\":\"Updated\"}"));
            var description = pool.submit(concurrentPatch(barrier, owner, route, "{\"description\":\"Offline\"}"));
            assertThat(name.get(15, TimeUnit.SECONDS)).isEqualTo(200);
            assertThat(description.get(15, TimeUnit.SECONDS)).isEqualTo(200);
        }
        request(get(route), owner, null).andExpect(jsonPath("$.name").value("Updated"))
                .andExpect(jsonPath("$.description").value("Offline"));
    }

    private Callable<Integer> concurrentPatch(CyclicBarrier barrier, Account user, String route, String body) {
        return () -> {
            barrier.await(10, TimeUnit.SECONDS);
            return request(patch(route), user, body).andReturn().getResponse().getStatus();
        };
    }

    private Account account() throws Exception {
        String email = UUID.randomUUID() + "@example.invalid";
        var registered = mvc.perform(post("/api/v1/auth/register").contentType(APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("name", "Tester", "email", email, "password", PASSWORD))))
                .andExpect(status().isCreated()).andReturn();
        var login = mvc.perform(post("/api/v1/auth/login").contentType(APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("email", email, "password", PASSWORD))))
                .andExpect(status().isOk()).andReturn();
        return new Account(UUID.fromString(json.readTree(registered.getResponse().getContentAsByteArray()).path("id").asText()),
                json.readTree(login.getResponse().getContentAsByteArray()).path("accessToken").asText());
    }

    private String create(Account owner, String name) throws Exception {
        var result = request(post(PATH), owner, json.writeValueAsString(Map.of("name", name)))
                .andExpect(status().isCreated()).andReturn();
        return json.readTree(result.getResponse().getContentAsByteArray()).path("id").asText();
    }

    private JsonNode problem(ResultActions actions) throws Exception {
        return json.readTree(actions.andExpect(status().isNotFound()).andReturn().getResponse().getContentAsByteArray());
    }

    private ResultActions request(MockHttpServletRequestBuilder builder, Account user, String body) throws Exception {
        builder.header("Authorization", "Bearer " + user.token());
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
