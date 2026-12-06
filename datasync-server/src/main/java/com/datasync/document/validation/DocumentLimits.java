package com.datasync.document.validation;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("datasync.documents")
public record DocumentLimits(
        @DefaultValue("262144") @Min(2) int maxBytes,
        @DefaultValue("32") @Min(1) @Max(128) int maxDepth) {}
