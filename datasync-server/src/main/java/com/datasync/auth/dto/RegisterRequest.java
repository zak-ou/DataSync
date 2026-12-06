package com.datasync.auth.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@JsonIgnoreProperties(ignoreUnknown = true)
public record RegisterRequest(@NotBlank @Size(max = 100) String name,
        @NotBlank @Email @Size(max = 254) String email,
        @NotBlank @Size(min = 12, max = 72) String password) {
    public RegisterRequest {
        email = email == null ? null : email.strip();
        name = name == null ? null : name.strip();
    }

    @Override
    public String toString() {
        return "RegisterRequest[redacted]";
    }
}
