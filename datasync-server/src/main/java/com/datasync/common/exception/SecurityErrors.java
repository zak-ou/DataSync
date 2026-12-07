package com.datasync.common.exception;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.stereotype.Component;

@lombok.extern.slf4j.Slf4j
@Component
@RequiredArgsConstructor
public class SecurityErrors {
    private final ObjectMapper json;

    public void unauthenticated(HttpServletRequest request, HttpServletResponse response,
            AuthenticationException failure) throws IOException {
        log.warn("HTTP authentication rejected method={}", request.getMethod());
        String code = failure instanceof OAuth2AuthenticationException oauth ? oauth.getError().getErrorCode() : "";
        if ("invalid_request".equals(code)) {
            response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer error=\"invalid_request\"");
            write(response, HttpStatus.BAD_REQUEST, "Invalid authentication request");
            return;
        }
        response.setHeader(HttpHeaders.WWW_AUTHENTICATE,
                "invalid_token".equals(code) ? "Bearer error=\"invalid_token\"" : "Bearer");
        write(response, HttpStatus.UNAUTHORIZED, "A valid credential is required");
    }

    public void denied(HttpServletRequest request, HttpServletResponse response,
            AccessDeniedException failure) throws IOException {
        log.warn("HTTP authorization denied method={}", request.getMethod());
        response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer error=\"insufficient_scope\"");
        write(response, HttpStatus.FORBIDDEN, "Access denied");
    }

    private void write(HttpServletResponse response, HttpStatus status, String detail) throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        json.writeValue(response.getOutputStream(), ProblemDetail.forStatusAndDetail(status, detail));
    }
}
