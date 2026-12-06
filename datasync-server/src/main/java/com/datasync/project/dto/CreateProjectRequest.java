package com.datasync.project.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@JsonIgnoreProperties(ignoreUnknown = true)
public record CreateProjectRequest(
        @NotBlank @Size(max = 100) String name,
        @Size(max = 500) String description) {
    public CreateProjectRequest {
        name = name == null ? null : name.strip();
    }
}
