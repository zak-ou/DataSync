package com.datasync.observability;

import com.datasync.support.PostgresTestConfiguration;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.prometheusmetrics.PrometheusMeterRegistry;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.actuate.observability.AutoConfigureObservability;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpHeaders.AUTHORIZATION;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "datasync.security.jwt.secret=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=",
        "datasync.observability.conflicts.refresh-interval=1h"
})
@AutoConfigureMockMvc
@AutoConfigureObservability(metrics = true, tracing = false)
@ActiveProfiles("test")
@Import(PostgresTestConfiguration.class)
class ObservabilityIntegrationTest {
    private static final String SCRAPE_TOKEN = "test-observability-token";
    private static final Pattern UUID_VALUE = Pattern.compile(
            "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");

    @Autowired MockMvc mvc;
    @Autowired MeterRegistry registry;

    @Test
    void prometheusRegistryIsTheConfiguredProductionRegistry() {
        assertThat(registry).isInstanceOf(PrometheusMeterRegistry.class);
    }

    @Test
    void exposesLivenessReadinessAndHealthWithoutTenantCredentials() throws Exception {
        mvc.perform(get("/actuator/health/liveness")).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
        mvc.perform(get("/actuator/health/readiness")).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
        mvc.perform(get("/actuator/health")).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.components").doesNotExist());
    }

    @Test
    void protectsPrometheusWithTheDedicatedInfrastructureToken() throws Exception {
        mvc.perform(get("/actuator/prometheus"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errorCode").value("OBSERVABILITY_UNAUTHORIZED"));
        mvc.perform(get("/actuator/prometheus").header(AUTHORIZATION, "Bearer wrong"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/actuator/prometheus").header(AUTHORIZATION, "Bearer " + SCRAPE_TOKEN))
                .andExpect(status().isOk());
    }

    @Test
    void exposesNoTenantSecretsOrIdentifiersInTheMetricsCatalog() throws Exception {
        String body = mvc.perform(get("/actuator/prometheus").header(AUTHORIZATION, "Bearer " + SCRAPE_TOKEN))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(body).contains("jvm_memory_used_bytes");
        assertThat(body).contains("application=\"datasync-server\"");
        assertThat(body).doesNotContain(SCRAPE_TOKEN);
        assertThat(body).doesNotContain("jdbc:postgresql");
        assertThat(body).doesNotContain("AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=");
        assertThat(UUID_VALUE.matcher(body).find()).as("tenant and resource identifiers must not be metric tags").isFalse();
    }

    @Test
    void propagatesASafeCorrelationIdAndGeneratesOneWhenAbsent() throws Exception {
        mvc.perform(get("/actuator/health/liveness").header("X-Request-ID", "integration-request-01"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Request-ID", "integration-request-01"));

        String generated = mvc.perform(get("/actuator/health/liveness"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getHeader("X-Request-ID");
        assertThat(generated).matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");
    }
}
