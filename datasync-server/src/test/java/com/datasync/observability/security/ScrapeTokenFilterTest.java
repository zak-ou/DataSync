package com.datasync.observability.security;

import jakarta.servlet.http.HttpServletRequest;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.assertj.core.api.Assertions.assertThat;

class ScrapeTokenFilterTest {
    @Test
    void protectsOnlyThePrometheusPathWithTheDedicatedToken() throws Exception {
        var filter = new ScrapeTokenFilter("scrape-secret");
        var request = new MockHttpServletRequest("GET", "/actuator/prometheus");
        request.addHeader("Authorization", "Bearer scrape-secret");
        var response = new MockHttpServletResponse();
        var called = new AtomicBoolean();
        var forwardedAuthorization = new AtomicReference<String>();

        filter.doFilter(request, response, (req, res) -> {
            called.set(true);
            forwardedAuthorization.set(((HttpServletRequest) req).getHeader("Authorization"));
        });

        assertThat(called).isTrue();
        assertThat(forwardedAuthorization).hasValue(null);
        assertThat(response.getStatus()).isEqualTo(200);
    }

    @Test
    void rejectsMissingWrongAndUnconfiguredTokens() throws Exception {
        for (var filter : new ScrapeTokenFilter[]{new ScrapeTokenFilter("scrape-secret"),
                new ScrapeTokenFilter(""), new ScrapeTokenFilter("   "), new ScrapeTokenFilter(null)}) {
            for (String authorization : new String[]{null, "", "Bearer ", "Bearer wrong", "Basic scrape-secret"}) {
                var request = new MockHttpServletRequest("GET", "/actuator/prometheus");
                if (authorization != null) {
                    request.addHeader("Authorization", authorization);
                }
                var response = new MockHttpServletResponse();
                var called = new AtomicBoolean();

                filter.doFilter(request, response, (req, res) -> called.set(true));

                if ("Bearer scrape-secret".equals(authorization) && filter != null
                        && response.getStatus() == 200) {
                    assertThat(called).isTrue();
                    continue;
                }
                assertThat(called).isFalse();
                assertThat(response.getStatus()).isEqualTo(401);
                assertThat(response.getHeader("WWW-Authenticate")).isEqualTo("Bearer");
                assertThat(response.getContentAsString()).contains("OBSERVABILITY_UNAUTHORIZED");
            }
        }
    }

    @Test
    void ignoresOtherPaths() throws Exception {
        var filter = new ScrapeTokenFilter("");
        var request = new MockHttpServletRequest("GET", "/actuator/health");
        var response = new MockHttpServletResponse();
        var called = new AtomicBoolean();

        filter.doFilter(request, response, (req, res) -> called.set(true));

        assertThat(called).isTrue();
        assertThat(response.getStatus()).isEqualTo(200);
    }
}
