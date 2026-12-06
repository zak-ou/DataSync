package com.datasync.sync.config;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("datasync.sync")
public record SyncProperties(
        @DefaultValue("50") @Min(1) @Max(1000) int maxBatchSize,
        @DefaultValue("2097152") @Min(1) @Max(16777216) int maxRequestBytes) {}
