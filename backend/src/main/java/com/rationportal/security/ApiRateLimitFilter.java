package com.rationportal.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.lang.NonNull;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Clock;
import java.util.HashMap;
import java.util.Map;

public class ApiRateLimitFilter extends OncePerRequestFilter {
    private static final int MAX_SOURCES = 10_000;
    private final Clock clock;
    private final int requestsPerMinute;
    private final int sensitiveRequestsPerMinute;
    private final Map<String, Bucket> buckets = new HashMap<>();
    private long activeMinute = -1;

    public ApiRateLimitFilter(int requestsPerMinute, int sensitiveRequestsPerMinute) {
        this(requestsPerMinute, sensitiveRequestsPerMinute, Clock.systemUTC());
    }

    ApiRateLimitFilter(int requestsPerMinute, int sensitiveRequestsPerMinute, Clock clock) {
        this.clock = clock;
        this.requestsPerMinute = Math.max(1, requestsPerMinute);
        this.sensitiveRequestsPerMinute = Math.max(1, sensitiveRequestsPerMinute);
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response,
                                    @NonNull FilterChain chain) throws ServletException, IOException {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        boolean sensitive = path.startsWith("/api/auth/") && !"GET".equals(request.getMethod())
                || path.startsWith("/api/ration-cards/verify/")
                || path.equals("/api/fps-distribution/otp")
                || path.equals("/api/fps-distribution/verify-otp")
                || path.equals("/api/fps-dealer-applications/register");
        boolean limited = path.startsWith("/api/") && !path.equals("/api/health") && !"OPTIONS".equals(request.getMethod());

        long second = clock.instant().getEpochSecond();
        if (limited && !allow(request.getRemoteAddr(), sensitive, second / 60)) {
            response.setStatus(429);
            response.setHeader("Retry-After", Long.toString(60 - second % 60));
            response.setContentType("application/json");
            response.getWriter().write("{\"message\":\"Too many requests. Please try again shortly.\"}");
            return;
        }
        chain.doFilter(request, response);
    }

    private synchronized boolean allow(String address, boolean sensitive, long minute) {
        if (minute != activeMinute) {
            buckets.clear();
            activeMinute = minute;
        }
        Bucket bucket = buckets.get(address);
        if (bucket == null) {
            if (buckets.size() >= MAX_SOURCES) return false;
            bucket = new Bucket();
            buckets.put(address, bucket);
        }
        if (bucket.total >= requestsPerMinute || sensitive && bucket.sensitive >= sensitiveRequestsPerMinute) {
            return false;
        }
        bucket.total++;
        if (sensitive) bucket.sensitive++;
        return true;
    }

    private static class Bucket {
        private int total;
        private int sensitive;
    }
}
