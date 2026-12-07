package com.datasync.observability.security;

import com.datasync.observability.metrics.SecurityMetrics;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.assertj.core.api.Assertions.assertThat;

class SecurityResponseMetricsFilterTest {
    private final SimpleMeterRegistry registry = new SimpleMeterRegistry();
    private final SecurityResponseMetricsFilter filter =
            new SecurityResponseMetricsFilter(new SecurityMetrics(registry));

    @Test
    void countsAuthorizationDenials() throws Exception {
        var response = new MockHttpServletResponse();
        filter.doFilter(new MockHttpServletRequest("GET", "/api/v1/projects"), response,
                (req, res) -> ((MockHttpServletResponse) res).setStatus(403));

        assertThat(registry.get("datasync.security.authorization.denied").counter().count()).isOne();
    }

    @Test
    void countsRateLimitRejections() throws Exception {
        var response = new MockHttpServletResponse();
        filter.doFilter(new MockHttpServletRequest("POST", "/api/v1/auth/login"), response,
                (req, res) -> ((MockHttpServletResponse) res).setStatus(429));

        assertThat(registry.get("datasync.security.rate.limit.rejections").counter().count()).isOne();
    }

    @Test
    void ignoresSuccessfulResponses() throws Exception {
        var response = new MockHttpServletResponse();
        filter.doFilter(new MockHttpServletRequest("GET", "/actuator/health"), response,
                (req, res) -> ((MockHttpServletResponse) res).setStatus(200));

        assertThat(registry.get("datasync.security.authorization.denied").counter().count()).isZero();
        assertThat(registry.get("datasync.security.rate.limit.rejections").counter().count()).isZero();
    }
}
