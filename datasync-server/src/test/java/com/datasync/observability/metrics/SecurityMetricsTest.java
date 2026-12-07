package com.datasync.observability.metrics;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class SecurityMetricsTest {
    private final SimpleMeterRegistry registry = new SimpleMeterRegistry();
    private final SecurityMetrics metrics = new SecurityMetrics(registry);

    @Test
    void recordsAuthenticationOutcomesWithBoundedPrincipalTypes() {
        metrics.authentication("SERVICE_ACCOUNT", true);
        metrics.authentication("DEVICE", false);
        metrics.authentication("unexpected", false);

        assertThat(registry.get("datasync.security.authentication.attempts")
                .tag("principal_type", "SERVICE_ACCOUNT").tag("outcome", "SUCCESS")
                .counter().count()).isOne();
        assertThat(registry.get("datasync.security.authentication.attempts")
                .tag("principal_type", "DEVICE").tag("outcome", "FAILURE")
                .counter().count()).isOne();
        assertThat(registry.get("datasync.security.authentication.attempts")
                .tag("principal_type", "PLATFORM_USER").counter().count()).isOne();
    }

    @Test
    void recordsDenialsRateLimitsAndRevocations() {
        metrics.authorizationDenied();
        metrics.rateLimitRejection();
        metrics.credentialRevoked("DEVICE_CREDENTIAL");
        metrics.credentialRevoked("anything-else");

        assertThat(registry.get("datasync.security.authorization.denied").counter().count()).isOne();
        assertThat(registry.get("datasync.security.rate.limit.rejections").counter().count()).isOne();
        assertThat(registry.get("datasync.security.credentials.revoked")
                .tag("type", "DEVICE_CREDENTIAL").counter().count()).isOne();
        assertThat(registry.get("datasync.security.credentials.revoked")
                .tag("type", "API_KEY").counter().count()).isOne();
    }
}
