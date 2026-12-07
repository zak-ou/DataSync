package com.datasync.auth;

import com.datasync.auth.dto.LoginRequest;
import com.datasync.auth.dto.RegisterRequest;
import com.datasync.auth.service.AuthService;
import com.datasync.common.exception.DuplicateEmailException;
import com.datasync.observability.metrics.SecurityMetrics;
import com.datasync.security.jwt.JwtService;
import com.datasync.security.principal.DataSyncPrincipal;
import com.datasync.user.entity.User;
import com.datasync.user.enums.UserRole;
import com.datasync.user.repository.UserRepository;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {
    private static final String EMAIL = "developer@example.invalid";
    private static final String PASSWORD = "fixture passphrase";

    @Mock UserRepository users;
    @Mock PasswordEncoder passwords;
    @Mock AuthenticationManager authentication;
    @Mock JwtService tokens;
    @Mock SecurityMetrics metrics;
    @InjectMocks AuthService service;

    @Test
    void normalizesAndHashesBeforeSavingAUser() {
        when(passwords.encode(PASSWORD)).thenReturn("encoded-fixture");
        when(users.saveAndFlush(any(User.class))).thenAnswer(call -> {
            User user = call.getArgument(0);
            assertThat(user.getPasswordHash()).isEqualTo("encoded-fixture");
            return user;
        });
        var result = service.register(new RegisterRequest(" Tester ", " Developer@EXAMPLE.INVALID ", PASSWORD));
        assertThat(result.name()).isEqualTo("Tester");
        assertThat(result.email()).isEqualTo(EMAIL);
        assertThat(result.role()).isEqualTo(UserRole.USER);
    }

    @Test
    void rejectsDuplicateBeforeHashing() {
        when(users.existsByEmail(EMAIL)).thenReturn(true);
        assertThatThrownBy(() -> service.register(new RegisterRequest("Tester", EMAIL, PASSWORD)))
                .isInstanceOf(DuplicateEmailException.class);
        verifyNoInteractions(passwords);
    }

    @Test
    void signsInThroughAuthenticationManager() {
        var user = new User("Tester", EMAIL, "encoded-fixture");
        var principal = new DataSyncPrincipal(user);
        var authenticated = UsernamePasswordAuthenticationToken.authenticated(principal, null, principal.getAuthorities());
        when(authentication.authenticate(any())).thenReturn(authenticated);
        when(users.findById(user.getId())).thenReturn(Optional.of(user));
        when(tokens.issue(user.getId(), UserRole.USER)).thenReturn("unit-test-token");
        when(tokens.expiresIn()).thenReturn(900L);
        var result = service.login(new LoginRequest(EMAIL, PASSWORD));
        assertThat(result.accessToken()).isEqualTo("unit-test-token");
        assertThat(result.tokenType()).isEqualTo("Bearer");
        assertThat(result.expiresIn()).isEqualTo(900L);
    }

    @Test
    void propagatesInvalidCredentialsWithoutIssuingToken() {
        when(authentication.authenticate(any())).thenThrow(new BadCredentialsException("Invalid credentials"));
        assertThatThrownBy(() -> service.login(new LoginRequest(EMAIL, PASSWORD)))
                .isInstanceOf(BadCredentialsException.class);
        verifyNoInteractions(tokens);
    }
}
