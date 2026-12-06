package com.datasync.security.service;

import com.datasync.user.entity.User;
import com.datasync.user.repository.UserRepository;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
public class CurrentUserService {
    private final UserRepository users;

    public User requireCurrentUser() {
        if (!(SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken authentication)
                || !authentication.isAuthenticated()) {
            throw invalidIdentity();
        }

        UUID id;
        try {
            id = UUID.fromString(authentication.getToken().getSubject());
        } catch (IllegalArgumentException | NullPointerException ex) {
            throw invalidIdentity();
        }

        return users.findById(id).orElseThrow(this::invalidIdentity);
    }

    private ResponseStatusException invalidIdentity() {
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED, "A valid platform identity is required");
    }
}
