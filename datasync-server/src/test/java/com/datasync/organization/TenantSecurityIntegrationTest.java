package com.datasync.organization;

import com.datasync.support.PostgresTestConfiguration;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.assertj.core.api.Assertions.assertThat;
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
class TenantSecurityIntegrationTest {
    private static final String ORGANIZATIONS = "/api/v1/organizations";
    private static final String PROJECTS = "/api/v1/projects";
    private static final String PASSWORD = "A strong fixture password!";
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;

    @Test
    void checksMembershipIndependentlyAcrossTenantsAndEnforcesRevocationOnExistingJwt() throws Exception {
        var owner = account();
        var member = account();
        String first = organization(owner);
        String second = organization(owner);
        UUID firstMembership = member(first, member, "VIEWER");
        member(second, member, "DEVELOPER");
        String firstProject = project(owner, first);
        String secondProject = project(owner, second);
        String thirdProject = project(owner, organization(owner));
        call(member, get(firstProject + "/collections")).andExpect(status().isOk());
        call(member, post(firstProject + "/collections"), """
                {"name":"read_only"}
                """).andExpect(status().isForbidden());
        call(member, post(secondProject + "/collections"), """
                {"name":"inventory"}
                """).andExpect(status().isCreated());
        call(member, get(secondProject + "/api-keys")).andExpect(status().isForbidden());
        call(member, get(thirdProject + "/conflicts")).andExpect(status().isNotFound());
        call(member, get(thirdProject + "/devices")).andExpect(status().isNotFound());
        call(owner, delete(first + "/members/" + firstMembership)).andExpect(status().isNoContent());
        call(member, get(firstProject + "/collections")).andExpect(status().isNotFound());
        call(member, get(secondProject + "/collections")).andExpect(status().isOk());
    }

    @Test
    void preventsEscalationAndSerializesOwnershipTransfer() throws Exception {
        Account owner = account();
        Account admin = account();
        Account otherAdmin = account();
        String organization = organization(owner);
        UUID otherMembership = member(organization, otherAdmin, "ADMIN");
        member(organization, admin, "ADMIN");
        call(admin, patch(organization + "/members/" + otherMembership), """
                {"role":"VIEWER"}
                """).andExpect(status().isForbidden());
        call(admin, post(organization + "/invitations"), """
                {"email":"outside@example.com","role":"OWNER"}
                """).andExpect(status().isForbidden());
        try (var workers = Executors.newFixedThreadPool(2)) {
            var first = workers.submit(() -> transfer(owner, organization, admin));
            var second = workers.submit(() -> transfer(owner, organization, otherAdmin));
            assertThat(first.get(20, TimeUnit.SECONDS) + second.get(20, TimeUnit.SECONDS)).isEqualTo(607);
        }
        assertThat(jdbc.queryForObject("""
                select count(*) from organization_members where organization_id=? and role='OWNER'
                """, Long.class, id(organization))).isOne();
        call(owner, get(organization + "/audit-events").param("action", "OWNERSHIP_TRANSFERRED"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    void exposesInvitationMetadataAndRequiresVerifiedEmailBeforeAcceptance() throws Exception {
        var owner = account();
        String organization = organization(owner);
        var invitation = body(call(owner, post(organization + "/invitations"), """
                {"email":"outside@example.com","role":"VIEWER"}
                """).andExpect(status().isCreated()).andExpect(header().string("Cache-Control", "no-store")));
        String id = invitation.path("invitation").path("id").asText();
        assertThat(jdbc.queryForObject("select octet_length(token_hash) from organization_invitations where id=?",
                Integer.class, UUID.fromString(id))).isEqualTo(32);
        call(owner, post(ORGANIZATIONS + "/invitations/accept"), """
                {"token":"unverified"}
                """).andExpect(status().isForbidden()).andExpect(jsonPath("$.errorCode").value("VERIFIED_EMAIL_REQUIRED"));
        call(owner, post(organization + "/invitations/" + id + "/revoke")).andExpect(status().isNoContent());
        call(owner, get(organization + "/invitations")).andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].status").value("REVOKED"));
    }

    @Test
    void restrictsServiceAndDeviceCredentialsByProjectScopeAndRevocation() throws Exception {
        var owner = account();
        String organization = organization(owner);
        String project = project(owner, organization);
        String otherProject = project(owner, organization);
        String device = device(owner, project);
        String otherDevice = device(owner, project);
        String otherProjectDevice = device(owner, otherProject);
        String collection = body(call(owner, post(project + "/collections"), """
                {"name":"inventory"}
                """).andExpect(status().isCreated())).path("id").asText();
        var key = body(call(owner, post(project + "/api-keys"), """
                {"name":"Read backend","scopes":["sync:pull","devices:provision"],"expiresInDays":90}
                """).andExpect(status().isCreated()).andExpect(header().string("Cache-Control", "no-store")));
        String secret = key.path("secret").asText();
        assertThat(jdbc.queryForObject("select octet_length(key_hash) from api_keys where id=?",
                Integer.class, UUID.fromString(key.path("id").asText()))).isEqualTo(32);
        var push = json.createObjectNode().put("deviceId", device);
        push.putArray("operations").addObject().put("operationId", UUID.randomUUID().toString())
                .put("documentId", UUID.randomUUID().toString()).put("collectionId", collection)
                .put("type", "CREATE").putObject("data").put("quantity", 1);
        mvc.perform(post(project + "/sync/push").header("X-API-Key", secret)
                .contentType(APPLICATION_JSON).content(push.toString())).andExpect(status().isForbidden());
        mvc.perform(get(otherProject + "/sync/pull").header("X-API-Key", secret).param("deviceId", otherProjectDevice))
                .andExpect(status().isNotFound());
        mvc.perform(get(project + "/sync/pull").header("X-API-Key", secret).param("deviceId", device))
                .andExpect(status().isOk());
        var credential = body(mvc.perform(post(project + "/devices/" + device + "/credentials")
                .header("X-API-Key", secret).contentType(APPLICATION_JSON).content("""
                        {"expiresInDays":90,"sharedProjectData":true}
                        """)).andExpect(status().isCreated()));
        String deviceAuth = "Device " + credential.path("secret").asText();
        mvc.perform(post(project + "/sync/push").header("Authorization", deviceAuth)
                .contentType(APPLICATION_JSON).content(push.toString())).andExpect(status().isOk())
                .andExpect(jsonPath("$.results[0].status").value("APPLIED"));
        mvc.perform(get(project + "/sync/pull").header("Authorization", deviceAuth).param("deviceId", device))
                .andExpect(status().isOk()).andExpect(jsonPath("$.count").value(1));
        push.put("deviceId", otherDevice);
        mvc.perform(post(project + "/sync/push").header("Authorization", deviceAuth)
                .contentType(APPLICATION_JSON).content(push.toString())).andExpect(status().isForbidden());
        mvc.perform(get(project + "/sync/pull").header("Authorization", deviceAuth).param("deviceId", otherDevice))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.errorCode").value("DEVICE_IDENTITY_MISMATCH"));
        mvc.perform(get(organization + "/members").header("Authorization", deviceAuth)).andExpect(status().isForbidden());
        mvc.perform(get(project + "/sync/pull").header("Authorization", deviceAuth).header("X-API-Key", secret)
                .param("deviceId", device)).andExpect(status().isUnauthorized());
        call(owner, post(project + "/api-keys/" + key.path("id").asText() + "/revoke")).andExpect(status().isNoContent());
        mvc.perform(get(project + "/sync/pull").header("X-API-Key", secret).param("deviceId", device))
                .andExpect(status().isUnauthorized());
        call(owner, post(project + "/devices/" + device + "/credentials/" + credential.path("id").asText() + "/revoke"))
                .andExpect(status().isNoContent());
        mvc.perform(get(project + "/sync/pull").header("Authorization", deviceAuth).param("deviceId", device))
                .andExpect(status().isUnauthorized());
        call(owner, get(organization + "/audit-events").param("projectId", id(project).toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(4));
    }

    @Test
    void expiredCredentialsAndSuspendedOrganizationsFailClosed() throws Exception {
        var owner = account();
        String organization = organization(owner);
        String project = project(owner, organization);
        String device = device(owner, project);
        var key = body(call(owner, post(project + "/api-keys"), """
                {"name":"Expiring key","scopes":["sync:pull"],"expiresInDays":1}
                """).andExpect(status().isCreated()));
        var credential = body(call(owner, post(project + "/devices/" + device + "/credentials"), """
                {"expiresInDays":1,"sharedProjectData":true}
                """).andExpect(status().isCreated()));
        jdbc.update("update api_keys set expires_at=now()-interval '1 second' where id=?",
                UUID.fromString(key.path("id").asText()));
        mvc.perform(get(project + "/sync/pull").header("X-API-Key", key.path("secret").asText()).param("deviceId", device))
                .andExpect(status().isUnauthorized());
        jdbc.update("update organizations set status='SUSPENDED' where id=?", id(organization));
        mvc.perform(get(project + "/sync/pull").header("Authorization", "Device " + credential.path("secret").asText())
                .param("deviceId", device)).andExpect(status().isUnauthorized());
        call(owner, get(project)).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("ORGANIZATION_SUSPENDED"));
    }

    private Account account() throws Exception {
        String email = UUID.randomUUID() + "@example.com";
        String login = json.createObjectNode().put("email", email).put("password", PASSWORD).toString();
        var registered = body(mvc.perform(post("/api/v1/auth/register").contentType(APPLICATION_JSON)
                .content(json.createObjectNode().put("name", "Tenant tester").put("email", email)
                        .put("password", PASSWORD).toString())).andExpect(status().isCreated()));
        var authenticated = body(mvc.perform(post("/api/v1/auth/login").contentType(APPLICATION_JSON).content(login))
                .andExpect(status().isOk()));
        return new Account(UUID.fromString(registered.path("id").asText()), authenticated.path("accessToken").asText());
    }

    private String organization(Account owner) throws Exception {
        var created = body(call(owner, post(ORGANIZATIONS), json.createObjectNode().put("name", "Team")
                .put("slug", "org-" + UUID.randomUUID()).toString()).andExpect(status().isCreated())
                .andExpect(jsonPath("$.myRole").value("OWNER")));
        return ORGANIZATIONS + "/" + created.path("id").asText();
    }

    private String project(Account owner, String organization) throws Exception {
        var created = body(call(owner, post(organization + "/projects"), """
                {"name":"Project"}
                """).andExpect(status().isCreated()));
        assertThat(created.path("organizationId").asText()).isEqualTo(id(organization).toString());
        return PROJECTS + "/" + created.path("id").asText();
    }

    private String device(Account owner, String project) throws Exception {
        return body(call(owner, post(project + "/devices"), """
                {"name":"Device","platform":"WEB"}
                """).andExpect(status().isCreated())).path("id").asText();
    }

    private UUID member(String organization, Account account, String role) {
        return jdbc.queryForObject("""
                insert into organization_members(organization_id,user_id,role) values (?,?,?) returning id
                """, UUID.class, id(organization), account.id(), role);
    }

    private int transfer(Account owner, String organization, Account target) throws Exception {
        return call(owner, post(organization + "/transfer-ownership"),
                json.createObjectNode().put("newOwnerUserId", target.id().toString()).toString())
                .andReturn().getResponse().getStatus();
    }

    private ResultActions call(Account account, MockHttpServletRequestBuilder request, String payload) throws Exception {
        return call(account, request.contentType(APPLICATION_JSON).content(payload));
    }

    private ResultActions call(Account account, MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request.header("Authorization", "Bearer " + account.token()));
    }

    private JsonNode body(ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsByteArray());
    }

    private static UUID id(String path) {
        return UUID.fromString(path.substring(path.lastIndexOf('/') + 1));
    }

    private record Account(UUID id, String token) {}
}
