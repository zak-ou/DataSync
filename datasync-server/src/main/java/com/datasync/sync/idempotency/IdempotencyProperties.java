package com.datasync.sync.idempotency;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("datasync.sync.idempotency")
public record IdempotencyProperties(@DefaultValue("5000") @Min(1) @Max(60000) int lockTimeoutMs) {}
