package com.datasync.auth;

import com.datasync.support.PostgresTestConfiguration;
import com.datasync.user.repository.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import java.util.List;
import java.time.Instant;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Bean;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "datasync.security.jwt.secret=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=")
@AutoConfigureMockMvc
@Import({PostgresTestConfiguration.class, AuthIntegrationTest.AdminFixture.class})
class AuthIntegrationTest {
    private static final String ROOT = "/api/v1/auth";
    private static final String PASSWORD = "test fixture phrase 123";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired UserRepository users;
    @Autowired PasswordEncoder passwords;
    @Autowired JwtEncoder encoder;

    @Test
    void rejectsExpiredWrongIssuerWrongAudienceAndModifiedTokensThroughFilters() throws Exception {
        Instant now = Instant.now();
        String token = signed("datasync-server", "datasync-platform", now.plusSeconds(60));
        String[] parts = token.split("\\.");
        parts[2] = (parts[2].startsWith("A") ? "B" : "A") + parts[2].substring(1);
        for (String invalid : List.of(
                signed("datasync-server", "datasync-platform", now.minusSeconds(30)),
                signed("wrong-issuer", "datasync-platform", now.plusSeconds(60)),
                signed("datasync-server", "wrong-audience", now.plusSeconds(60)),
                String.join(".", parts))) {
            mvc.perform(get(ROOT + "/me").header("Authorization", "Bearer " + invalid))
                    .andExpect(status().isUnauthorized())
                    .andExpect(header().string("WWW-Authenticate", "Bearer error=\"invalid_token\""));
        }
    }

    private String signed(String issuer, String audience, Instant expiresAt) {
        return signed(issuer, audience, expiresAt, "USER");
    }

    private String signed(String issuer, String audience, Instant expiresAt, String role) {
        var claims = JwtClaimsSet.builder().issuer(issuer).audience(List.of(audience))
                .subject(UUID.randomUUID().toString()).id(UUID.randomUUID().toString())
                .claim("roles", List.of(role)).issuedAt(Instant.now().minusSeconds(120)).expiresAt(expiresAt).build();
        return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
    }

    @Test
    void registersAndSignsInWithCanonicalEmailAndReturnsOnlyOwnProfile() throws Exception {
        String email = UUID.randomUUID() + "@example.invalid";
        mvc.perform(post(ROOT + "/register").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("name", " Tester ", "email", " " + email.toUpperCase(java.util.Locale.ROOT) + " ",
                                "password", PASSWORD, "role", "ADMIN"))))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.role").value("USER"))
                .andExpect(jsonPath("$.email").value(email)).andExpect(jsonPath("$.passwordHash").doesNotExist());
        var user = users.findByEmail(email).orElseThrow();
        assertThat(passwords.matches(PASSWORD, user.getPasswordHash())).isTrue();

        String otherRegistration = body(UUID.randomUUID() + "@example.invalid", PASSWORD, true);
        mvc.perform(post(ROOT + "/register").contentType(MediaType.APPLICATION_JSON).content(otherRegistration))
                .andExpect(status().isCreated());
        mvc.perform(post(ROOT + "/register").contentType(MediaType.APPLICATION_JSON).content(body(email, PASSWORD, true)))
                .andExpect(status().isConflict());

        String login = mvc.perform(post(ROOT + "/login").contentType(MediaType.APPLICATION_JSON)
                        .content(body(email, PASSWORD, false)))
                .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.expiresIn").value(900)).andExpect(jsonPath("$.user.passwordHash").doesNotExist())
                .andReturn().getResponse().getContentAsString();
        String bearer = "Bearer " + json.readTree(login).path("accessToken").asText();

        mvc.perform(get(ROOT + "/me").header("Authorization", bearer))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(user.getId().toString()))
                .andExpect(jsonPath("$.email").value(email)).andExpect(jsonPath("$.role").value("USER"));
        mvc.perform(get("/actuator/info").header("Authorization", bearer)).andExpect(status().isForbidden());
        mvc.perform(get("/v3/api-docs").header("Authorization", bearer)).andExpect(status().isForbidden());

        mvc.perform(post(ROOT + "/login").contentType(MediaType.APPLICATION_JSON)
                        .content(body(email, "wrong passphrase", false)))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.detail").value("Invalid credentials"))
                .andExpect(jsonPath("$.accessToken").doesNotExist());
    }

    @Test
    void rejectsMissingCredentialsAndInvalidInputs() throws Exception {
        mvc.perform(get(ROOT + "/me")).andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", "Bearer"));
        mvc.perform(post(ROOT + "/login").contentType(MediaType.APPLICATION_JSON)
                        .content(body("unknown@example.invalid", PASSWORD, false)))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.detail").value("Invalid credentials"));
        mvc.perform(post(ROOT + "/register").contentType(MediaType.APPLICATION_JSON)
                        .content(body("valid@example.invalid", "é".repeat(37), true)))
                .andExpect(status().isBadRequest());
        mvc.perform(post(ROOT + "/register").contentType(MediaType.APPLICATION_JSON).content("{"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.detail").value("Invalid JSON request"));
    }

    @Test
    void rejectsOversizeBody() throws Exception {
        mvc.perform(post(ROOT + "/login").contentType(MediaType.APPLICATION_JSON)
                        .content(body("unknown@example.invalid", "a".repeat(16500), false)))
                .andExpect(status().isPayloadTooLarge());
    }

    @Test
    void concurrentRequestsCreateOneAccount() throws Exception {
        String email = UUID.randomUUID() + "@example.invalid";
        String request = body(email, PASSWORD, true);
        var barrier = new java.util.concurrent.CyclicBarrier(2);
        try (var executor = java.util.concurrent.Executors.newFixedThreadPool(2)) {
            java.util.concurrent.Callable<Integer> register = () -> {
                barrier.await(10, java.util.concurrent.TimeUnit.SECONDS);
                return mvc.perform(post(ROOT + "/register").contentType(MediaType.APPLICATION_JSON).content(request))
                        .andReturn().getResponse().getStatus();
            };
            var first = executor.submit(register);
            var second = executor.submit(register);
            assertThat(List.of(first.get(20, java.util.concurrent.TimeUnit.SECONDS),
                    second.get(20, java.util.concurrent.TimeUnit.SECONDS))).containsExactlyInAnyOrder(201, 409);
        }
    }

    @Test
    void enforcesAdminRoleUsingProductionJwtConverter() throws Exception {
        Instant expiry = Instant.now().plusSeconds(60);
        for (String role : List.of("USER", "ADMIN")) {
            String jwt = signed("datasync-server", "datasync-platform", expiry, role);
            mvc.perform(get("/test-fixtures/admin").header("Authorization", "Bearer " + jwt))
                    .andExpect(status().is(role.equals("USER") ? 403 : 200));
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class AdminFixture {
        @Bean
        @Order(0)
        SecurityFilterChain adminFixtureChain(HttpSecurity http, JwtAuthenticationConverter converter)
                throws Exception {
            return http.securityMatcher("/test-fixtures/admin")
                    .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                    .authorizeHttpRequests(auth -> auth.anyRequest().hasRole("ADMIN"))
                    .oauth2ResourceServer(resource -> resource.jwt(jwt -> jwt.jwtAuthenticationConverter(converter)))
                    .build();
        }

        @Bean
        AdminEndpoint adminEndpoint() {
            return new AdminEndpoint();
        }
    }

    @org.springframework.boot.test.context.TestComponent
    @RestController
    static class AdminEndpoint {
        @GetMapping("/test-fixtures/admin")
        String admin() {
            return "OK";
        }
    }

    private String body(String email, String password, boolean register) throws Exception {
        return json.writeValueAsString(register ? Map.of("name", "Tester", "email", email, "password", password)
                : Map.of("email", email, "password", password));
    }
}
