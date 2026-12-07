package com.datasync.conflict;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import java.util.UUID;

public record ResolveConflictRequest(@NotNull UUID resolutionId, @NotNull ManualResolutionDecision decision,
        @NotNull @PositiveOrZero Long expectedServerVersion, JsonNode resolvedData) {}
