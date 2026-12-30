package com.jjoaooliveira.shortener.infrastructure;

import java.io.IOException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.TimeMeter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
class Bucket4jRateLimitFilter extends OncePerRequestFilter {
    private final ConcurrentMap<String, Bucket> buckets = new ConcurrentHashMap<>();
    private final Bandwidth limit;
    private final TimeMeter timeMeter;

    @Autowired
    Bucket4jRateLimitFilter(RateLimitProperties properties) {
        this(properties, TimeMeter.SYSTEM_MILLISECONDS);
    }

    Bucket4jRateLimitFilter(RateLimitProperties properties, TimeMeter timeMeter) {
        // Built here so that a limit Bucket4j does not support stops the startup instead of failing each request.
        this.limit = Bandwidth.builder()
            .capacity(properties.capacity())
            .refillGreedy(properties.capacity(), properties.period())
            .build();
        this.timeMeter = timeMeter;
    }

    @Override
    protected void doFilterInternal(
        HttpServletRequest request,
        HttpServletResponse response,
        FilterChain filterChain
    ) throws ServletException, IOException {
        Bucket bucket = buckets.computeIfAbsent(request.getRemoteAddr(), ip -> newBucket());
        var probe = bucket.tryConsumeAndReturnRemaining(1);

        if (probe.isConsumed()) {
            filterChain.doFilter(request, response);
            return;
        }

        long retryAfterSeconds = Math.max(1, (probe.getNanosToWaitForRefill() + 999_999_999L) / 1_000_000_000L);
        response.setHeader("Retry-After", Long.toString(retryAfterSeconds));
        response.sendError(HttpStatus.TOO_MANY_REQUESTS.value(), "Rate limit exceeded");
    }

    private Bucket newBucket() {
        return Bucket.builder()
            .addLimit(limit)
            .withCustomTimePrecision(timeMeter)
            .build();
    }
}
