package com.datasync.device;

import com.datasync.device.enums.DevicePlatform;
import com.datasync.device.repository.DeviceRepository;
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
class DeviceIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired DeviceRepository devices;
    @Autowired JdbcTemplate jdbc;
    @Autowired JwtEncoder encoder;
    @Autowired JwtService jwtService;

    @Test
    void registersAllPlatformsWithDistinctServerIdentitiesAndPersistedAudit() throws Exception {
        Account owner = account();
        String path = devicePath(project(owner));
        var ids = new ArrayList<UUID>();
        for (DevicePlatform platform : DevicePlatform.values()) {
            var result = request(post(path), owner.token(), "{\"name\":\"  Tablet  \",\"platform\":\"" + platform + "\"}")
                    .andExpect(status().isCreated()).andExpect(jsonPath("$.name").value("Tablet"))
                    .andExpect(jsonPath("$.platform").value(platform.name()))
                    .andExpect(jsonPath("$.registeredBy").value(owner.id().toString()))
                    .andExpect(jsonPath("$.lastSyncAt").value(org.hamcrest.Matchers.nullValue()))
                    .andExpect(jsonPath("$.project").doesNotExist()).andReturn();
            JsonNode device = json.readTree(result.getResponse().getContentAsByteArray());
            UUID id = UUID.fromString(device.path("id").asText());
            ids.add(id);
            UUID projectId = UUID.fromString(device.path("projectId").asText());
            var stored = devices.findByIdAndProjectId(id, projectId).orElseThrow();
            assertThat(stored.getPlatform()).isEqualTo(platform);
            assertThat(stored.getLastSyncAt()).isNull();
            assertThat(result.getResponse().getHeader("Location")).isEqualTo(path + "/" + id);
            request(get(path + "/" + id), owner.token(), null).andExpect(status().isOk())
                    .andExpect(content().json(device.toString()));
        }
        assertThat(ids).doesNotHaveDuplicates();
    }

    @Test
    void scopesRowsAndCountsWithDeterministicPagination() throws Exception {
        Account owner = account();
        UUID projectId = project(owner);
        String path = devicePath(projectId);
        String other = devicePath(project(owner));
        var ids = new ArrayList<String>();
        for (int i = 0; i < 3; i++) {
            ids.add(device(path, owner));
        }
        device(other, owner);
        device(other, owner);
        jdbc.update("update devices set created_at = TIMESTAMPTZ '2026-01-01 00:00:00Z' where project_id = ?",
                projectId);
        ids.sort(Comparator.reverseOrder());
        request(get(path).param("size", "2"), owner.token(), null).andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.content[0].id").value(ids.get(0)))
                .andExpect(jsonPath("$.content[1].id").value(ids.get(1)))
                .andExpect(jsonPath("$.totalElements").value(3)).andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.hasNext").value(true)).andExpect(jsonPath("$.hasPrevious").value(false));
        request(get(path).param("size", "2").param("page", "1"), owner.token(), null)
                .andExpect(jsonPath("$.content[0].id").value(ids.get(2))).andExpect(jsonPath("$.hasNext").value(false));
        request(get(path).param("size", "2").param("page", "2"), owner.token(), null)
                .andExpect(jsonPath("$.content").isEmpty());
        request(get(path).param("size", "100"), owner.token(), null).andExpect(status().isOk());
        request(get(path), owner.token(), null).andExpect(jsonPath("$.size").value(20));
    }

    @Test
    void rejectsForeignProjectForAllOperationsEvenForAdmin() throws Exception {
        Account owner = account();
        Account foreign = account();
        UUID projectId = project(owner);
        String path = devicePath(projectId);
        String id = device(path, owner);
        for (String token : List.of(foreign.token(), jwtService.issue(foreign.id(), UserRole.ADMIN))) {
            request(post(path), token, "{\"name\":\"Foreign\",\"platform\":\"WEB\"}").andExpect(status().isNotFound());
            request(get(path), token, null).andExpect(status().isNotFound());
            request(get(path + "/" + id), token, null).andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.name").doesNotExist());
            request(patch(path + "/" + id), token, "{\"name\":\"Foreign\"}").andExpect(status().isNotFound());
        }
        assertThat(devices.countByProjectId(projectId)).isOne();
        request(get(path + "/" + id), owner.token(), null).andExpect(jsonPath("$.name").value("Tablet"));
        request(delete(path + "/" + id), owner.token(), null).andExpect(status().isForbidden());
    }

    @Test
    void rejectsDeviceIdFromAnotherOwnedProject() throws Exception {
        Account owner = account();
        String path = devicePath(project(owner));
        String other = devicePath(project(owner));
        String deviceId = device(other, owner);
        request(get(path + "/" + deviceId), owner.token(), null).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Device not found"));
        request(patch(path + "/" + deviceId), owner.token(), "{\"name\":\"Wrong\"}").andExpect(status().isNotFound());
        request(get(path + "/" + UUID.randomUUID()), owner.token(), null).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Device not found"));
        request(get(other + "/" + deviceId), owner.token(), null).andExpect(jsonPath("$.name").value("Tablet"));
    }

    @Test
    void renamesAndPreservesIdentityPlatformAndSyncTimestamp() throws Exception {
        Account owner = account();
        UUID projectId = project(owner);
        String path = devicePath(projectId);
        UUID id = UUID.fromString(device(path, owner));
        String item = path + "/" + id;
        request(patch(item), owner.token(), "{\"name\":\"First rename\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.lastSyncAt").value(org.hamcrest.Matchers.nullValue()));

        jdbc.update("update devices set last_sync_at = TIMESTAMPTZ '2026-01-01 10:00:00Z' where id = ?", id);
        request(get(item), owner.token(), null).andExpect(jsonPath("$.lastSyncAt").value("2026-01-01T10:00:00Z"));
        request(patch(item), owner.token(), "{\"name\":\"  New name  \"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id.toString())).andExpect(jsonPath("$.projectId").value(projectId.toString()))
                .andExpect(jsonPath("$.registeredBy").value(owner.id().toString()))
                .andExpect(jsonPath("$.lastSyncAt").value("2026-01-01T10:00:00Z"))
                .andExpect(jsonPath("$.platform").value("ANDROID"));
        var stored = devices.findByIdAndProjectId(id, projectId).orElseThrow();
        assertThat(stored.getName()).isEqualTo("New name");
        assertThat(stored.getLastSyncAt()).isEqualTo(Instant.parse("2026-01-01T10:00:00Z"));
    }

    @Test
    void validatesRequestFieldsAndPathAndPagination() throws Exception {
        Account owner = account();
        UUID projectId = project(owner);
        String path = devicePath(projectId);
        String item = path + "/" + device(path, owner);
        for (String invalid : List.of("{}", "{", "{\"platform\":\"WEB\"}", "{\"name\":\"Tablet\"}",
                "{\"name\":\"\",\"platform\":\"WEB\"}", "{\"name\":\"  \",\"platform\":\"WEB\"}",
                "{\"name\":\"Tablet\",\"platform\":\"FUTURE\"}", "{\"name\":\"Tablet\",\"platform\":0}",
                json.writeValueAsString(Map.of("name", "a".repeat(101), "platform", "WEB")))) {
            request(post(path), owner.token(), invalid).andExpect(status().isBadRequest());
        }
        for (String field : List.of("id", "projectId", "registeredBy", "lastSyncAt", "createdAt", "updatedAt", "unknown")) {
            request(post(path), owner.token(),
                    json.writeValueAsString(Map.of("name", "Tablet", "platform", "WEB", field, "ignored")))
                    .andExpect(status().isBadRequest());
        }
        for (String field : List.of("id", "projectId", "registeredBy", "platform", "lastSyncAt", "createdAt", "updatedAt")) {
            request(patch(item), owner.token(), "{\"name\":\"Renamed\",\"" + field + "\":null}")
                    .andExpect(status().isBadRequest());
        }
        for (String invalid : List.of("{}", "{\"name\":null}", "{\"name\":\" \"}", "{\"name\":12}",
                json.writeValueAsString(Map.of("name", "a".repeat(101))))) {
            request(patch(item), owner.token(), invalid).andExpect(status().isBadRequest());
        }
        request(get(path + "/invalid"), owner.token(), null).andExpect(status().isBadRequest());
        request(get("/api/v1/projects/invalid/devices"), owner.token(), null).andExpect(status().isBadRequest());
        for (String size : List.of("0", "101", "text")) {
            request(get(path).param("size", size), owner.token(), null).andExpect(status().isBadRequest());
        }
        request(get(path).param("page", "-1"), owner.token(), null).andExpect(status().isBadRequest());
        assertThat(devices.countByProjectId(projectId)).isOne();
        request(get(item), owner.token(), null).andExpect(jsonPath("$.name").value("Tablet"));
    }

    @Test
    void requiresValidBearerOnAllRoutes() throws Exception {
        Account owner = account();
        UUID projectId = project(owner);
        String path = devicePath(projectId);
        mvc.perform(post(path).contentType(APPLICATION_JSON).content("{\"name\":\"Tablet\",\"platform\":\"WEB\"}"))
                .andExpect(status().isUnauthorized());
        assertThat(devices.countByProjectId(projectId)).isZero();
        String item = path + "/" + device(path, owner);
        mvc.perform(get(path)).andExpect(status().isUnauthorized());
        mvc.perform(get(item)).andExpect(status().isUnauthorized());
        mvc.perform(patch(item).contentType(APPLICATION_JSON).content("{\"name\":\"Changed\"}"))
                .andExpect(status().isUnauthorized());
        String token = owner.token();
        int signature = token.lastIndexOf('.') + 1;
        String invalidSignature = token.substring(0, signature) + (token.charAt(signature) == 'A' ? "B" : "A")
                + token.substring(signature + 1);
        for (String invalid : List.of(invalidSignature, sign(owner.id(), "datasync-platform", -60),
                sign(owner.id(), "other-audience", 60))) {
            request(get(item), invalid, null).andExpect(status().isUnauthorized());
        }
    }

    private Account account() throws Exception {
        String email = UUID.randomUUID() + "@example.invalid";
        String password = "device fixture passphrase";
        JsonNode profile = read(request(post("/api/v1/auth/register"), null,
                json.writeValueAsString(Map.of("name", "Tester", "email", email, "password", password)))
                .andExpect(status().isCreated()));
        JsonNode login = read(request(post("/api/v1/auth/login"), null,
                json.writeValueAsString(Map.of("email", email, "password", password))).andExpect(status().isOk()));
        return new Account(UUID.fromString(profile.path("id").asText()), login.path("accessToken").asText());
    }

    private UUID project(Account user) throws Exception {
        return UUID.fromString(read(request(post("/api/v1/projects"), user.token(), "{\"name\":\"Devices\"}")
                .andExpect(status().isCreated())).path("id").asText());
    }

    private String device(String path, Account user) throws Exception {
        return read(request(post(path), user.token(), "{\"name\":\"Tablet\",\"platform\":\"ANDROID\"}")
                .andExpect(status().isCreated())).path("id").asText();
    }

    private String devicePath(UUID projectId) {
        return "/api/v1/projects/" + projectId + "/devices";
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
