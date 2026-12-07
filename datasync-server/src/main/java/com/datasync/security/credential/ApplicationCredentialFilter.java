package com.datasync.security.credential;

import com.datasync.common.exception.SecurityErrors;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Collections;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

public final class ApplicationCredentialFilter extends OncePerRequestFilter {
    private final AuthenticationManager manager;
    private final SecurityErrors errors;

    public ApplicationCredentialFilter(AuthenticationManager manager, SecurityErrors errors) {
        this.manager = manager;
        this.errors = errors;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        var authorization = Collections.list(request.getHeaders("Authorization"));
        var keys = Collections.list(request.getHeaders("X-API-Key"));
        if (authorization.size() > 1 || keys.size() > 1 || (!authorization.isEmpty() && !keys.isEmpty())) {
            errors.unauthenticated(request, response, new BadCredentialsException("Ambiguous credentials"));
            return;
        }
        String value = authorization.isEmpty() ? "" : authorization.getFirst();
        boolean device = value.regionMatches(true, 0, "Device ", 0, 7);
        if (device || !keys.isEmpty()) {
            try {
                var authenticated = manager.authenticate(new CredentialAuthenticationProvider.PresentedCredential(
                        device ? value.substring(7) : keys.getFirst(), device));
                var context = SecurityContextHolder.createEmptyContext();
                context.setAuthentication(authenticated);
                SecurityContextHolder.setContext(context);
            } catch (AuthenticationException ex) {
                errors.unauthenticated(request, response, ex);
                return;
            }
        }
        try {
            chain.doFilter(request, response);
        } finally {
            if (device || !keys.isEmpty()) {
                SecurityContextHolder.clearContext();
            }
        }
    }
}
