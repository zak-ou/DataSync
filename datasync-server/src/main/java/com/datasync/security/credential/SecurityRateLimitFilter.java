package com.datasync.security.credential;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Clock;
import java.util.HashMap;
import java.util.Map;
import org.springframework.web.filter.OncePerRequestFilter;

public final class SecurityRateLimitFilter extends OncePerRequestFilter {
    private static final int MAX_CLIENTS = 10000;
    private final Map<String, Integer> counts = new HashMap<>();
    private final Clock clock;
    private final int limit;
    private long minute = Long.MIN_VALUE;

    public SecurityRateLimitFilter(Clock clock, int limit) {
        this.clock = clock;
        this.limit = limit;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        return !"POST".equals(request.getMethod()) || !(path.startsWith("/api/v1/auth/")
                || path.contains("/invitations") || path.endsWith("/credentials") || path.endsWith("/api-keys"));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (allow(request.getRemoteAddr())) {
            chain.doFilter(request, response);
            return;
        }
        response.setStatus(429);
        response.setHeader("Retry-After", Long.toString(60 - Math.floorMod(clock.instant().getEpochSecond(), 60)));
        response.setContentType("application/problem+json");
        response.getWriter().write("""
                {"status":429,"title":"Too Many Requests","errorCode":"SECURITY_RATE_LIMIT"}
                """);
    }

    private synchronized boolean allow(String address) {
        long now = Math.floorDiv(clock.instant().getEpochSecond(), 60);
        if (now != minute) {
            counts.clear();
            minute = now;
        }
        if (!counts.containsKey(address) && counts.size() >= MAX_CLIENTS) {
            return false;
        }
        int count = counts.getOrDefault(address, 0);
        if (count >= limit) {
            return false;
        }
        counts.put(address, count + 1);
        return true;
    }
}
