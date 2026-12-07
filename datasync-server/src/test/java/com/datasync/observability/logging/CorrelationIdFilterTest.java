package com.datasync.observability.logging;

import jakarta.servlet.FilterChain;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CorrelationIdFilterTest {
    private final CorrelationIdFilter filter = new CorrelationIdFilter();

    @AfterEach
    void clearMdc() {
        MDC.clear();
    }

    @Test
    void acceptsOneSafeCallerIdAndEchoesIt() throws Exception {
        var request = new MockHttpServletRequest("GET", "/actuator/health");
        request.addHeader(CorrelationIdFilter.HEADER, "checkout-01.example:42");
        var response = new MockHttpServletResponse();
        var observed = new AtomicReference<String>();
        FilterChain chain = (req, res) -> observed.set(MDC.get(CorrelationIdFilter.MDC_KEY));

        filter.doFilter(request, response, chain);

        assertThat(observed).hasValue("checkout-01.example:42");
        assertThat(response.getHeader(CorrelationIdFilter.HEADER)).isEqualTo("checkout-01.example:42");
        assertThat(MDC.get(CorrelationIdFilter.MDC_KEY)).isNull();
    }

    @Test
    void replacesUnsafeOrDuplicateCallerIdsWithAGeneratedUuid() throws Exception {
        for (String unsafe : new String[]{"short", "bad value with spaces", "line\nbreak"}) {
            var request = new MockHttpServletRequest("GET", "/actuator/health");
            request.addHeader(CorrelationIdFilter.HEADER, unsafe);
            var response = new MockHttpServletResponse();

            filter.doFilter(request, response, (req, res) -> {});

            assertThat(response.getHeader(CorrelationIdFilter.HEADER))
                    .isNotEqualTo(unsafe)
                    .matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");
        }

        var duplicate = new MockHttpServletRequest("GET", "/actuator/health");
        duplicate.addHeader(CorrelationIdFilter.HEADER, "request-one");
        duplicate.addHeader(CorrelationIdFilter.HEADER, "request-two");
        var response = new MockHttpServletResponse();
        filter.doFilter(duplicate, response, (req, res) -> {});
        assertThat(response.getHeader(CorrelationIdFilter.HEADER)).isNotIn("request-one", "request-two")
                .matches("[0-9a-f-]{36}");
    }

    @Test
    void restoresPreviousMdcAndClearsItOnFailure() {
        MDC.put(CorrelationIdFilter.MDC_KEY, "outer-request");
        var request = new MockHttpServletRequest("GET", "/actuator/health");
        var response = new MockHttpServletResponse();

        assertThatThrownBy(() -> filter.doFilter(request, response,
                (req, res) -> { throw new IllegalStateException("boom"); }))
                .isInstanceOf(IllegalStateException.class);

        assertThat(MDC.get(CorrelationIdFilter.MDC_KEY)).isEqualTo("outer-request");
        assertThat(response.getHeader(CorrelationIdFilter.HEADER)).isNotBlank();
        assertThat(UUID.fromString(response.getHeader(CorrelationIdFilter.HEADER))).isNotNull();
    }
}
