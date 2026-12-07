package com.datasync.auth.service;

import com.datasync.auth.dto.*;
import com.datasync.auth.mapper.UserMapper;
import com.datasync.common.exception.DuplicateEmailException;
import com.datasync.observability.metrics.SecurityMetrics;
import com.datasync.security.jwt.JwtService;
import com.datasync.security.principal.DataSyncPrincipal;
import com.datasync.user.entity.User;
import com.datasync.user.repository.UserRepository;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
public class AuthService {
    private final UserRepository users;
    private final PasswordEncoder passwords;
    private final AuthenticationManager authentication;
    private final JwtService tokens;
    private final SecurityMetrics metrics;

    public UserResponse register(RegisterRequest request) {
        validatePasswordBytes(request.password());
        String email = normalizeEmail(request.email());
        if (users.existsByEmail(email)) {
            throw new DuplicateEmailException();
        }
        User user = new User(request.name(), email, passwords.encode(request.password()));
        try {
            return UserMapper.toResponse(users.saveAndFlush(user));
        } catch (DataIntegrityViolationException ex) {
            for (Throwable cause = ex; cause != null; cause = cause.getCause()) {
                if (cause instanceof ConstraintViolationException violation
                        && "23505".equals(violation.getSQLState())
                        && "uk_user_email".equals(violation.getConstraintName())) {
                    throw new DuplicateEmailException();
                }
            }
            throw ex;
        }
    }

    public AuthResponse login(LoginRequest request) {
        validatePasswordBytes(request.password());
        try {
            var result = authentication.authenticate(UsernamePasswordAuthenticationToken.unauthenticated(
                    normalizeEmail(request.email()), request.password()));
            var principal = (DataSyncPrincipal) result.getPrincipal();
            User user = users.findById(principal.userId())
                    .orElseThrow(() -> new BadCredentialsException("Invalid credentials"));
            metrics.authentication("PLATFORM_USER", true);
            return new AuthResponse(tokens.issue(user.getId(), user.getRole()), "Bearer", tokens.expiresIn(),
                    UserMapper.toResponse(user));
        } catch (AuthenticationException failure) {
            metrics.authentication("PLATFORM_USER", false);
            throw failure;
        }
    }

    public UserResponse profile(UUID userId) {
        return users.findById(userId).map(UserMapper::toResponse)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
    }

    private String normalizeEmail(String email) {
        return email.toLowerCase(Locale.ROOT);
    }

    private void validatePasswordBytes(String password) {
        if (password.getBytes(StandardCharsets.UTF_8).length > 72
                || !StandardCharsets.UTF_8.newEncoder().canEncode(password)
                || password.indexOf('\0') >= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unsupported password encoding or length");
        }
    }
}
