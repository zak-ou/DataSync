package com.datasync.observability.metrics;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;

@Component
public class SecurityMetrics {
    private final MeterRegistry registry;
    private final Counter denied;
    private final Counter rateLimitRejections;

    public SecurityMetrics(MeterRegistry registry) {
        this.registry = registry;
        denied = Counter.builder("datasync.security.authorization.denied")
                .description("Requests denied by authorization checks").register(registry);
        rateLimitRejections = Counter.builder("datasync.security.rate.limit.rejections")
                .description("Sensitive requests rejected by the in-memory rate limiter").register(registry);
    }

    public void authentication(String principalType, boolean success) {
        String safeType = switch (principalType) {
            case "SERVICE_ACCOUNT", "DEVICE" -> principalType;
            default -> "PLATFORM_USER";
        };
        registry.counter("datasync.security.authentication.attempts", "principal_type", safeType,
                "outcome", success ? "SUCCESS" : "FAILURE").increment();
    }

    public void authorizationDenied() {
        denied.increment();
    }

    public void rateLimitRejection() {
        rateLimitRejections.increment();
    }

    public void credentialRevoked(String type) {
        registry.counter("datasync.security.credentials.revoked", "type",
                "DEVICE_CREDENTIAL".equals(type) ? "DEVICE_CREDENTIAL" : "API_KEY").increment();
    }
}
