package com.jjoaooliveira.shortener.infrastructure;

import java.io.IOException;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.atomic.AtomicLong;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.ConsumptionProbe;
import io.github.bucket4j.TimeMeter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
class Bucket4jRateLimitFilter extends OncePerRequestFilter {
    private static final int IPV6_NETWORK_BYTES = 8;

    private final ConcurrentMap<String, Bucket> buckets = new ConcurrentHashMap<>();
    private final Bandwidth limit;
    private final long cleanupIntervalNanos;
    private final TimeMeter timeMeter;
    private final AtomicLong lastCleanup;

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
        this.cleanupIntervalNanos = properties.period().toNanos();
        this.timeMeter = timeMeter;
        this.lastCleanup = new AtomicLong(timeMeter.currentTimeNanos());
    }

    @Override
    protected void doFilterInternal(
        HttpServletRequest request,
        HttpServletResponse response,
        FilterChain filterChain
    ) throws ServletException, IOException {
        removeFullBucketsPeriodically();
        var probe = consume(clientKey(request.getRemoteAddr()));

        if (probe.isConsumed()) {
            filterChain.doFilter(request, response);
            return;
        }

        long retryAfterSeconds = Math.max(1, (probe.getNanosToWaitForRefill() + 999_999_999L) / 1_000_000_000L);
        response.setHeader("Retry-After", Long.toString(retryAfterSeconds));
        response.sendError(HttpStatus.TOO_MANY_REQUESTS.value(), "Rate limit exceeded");
    }

    /** An IPv6 client usually owns a whole /64 and could change address on each request, so the network is the key. */
    private static String clientKey(String address) {
        // Only IPv6 has colons.
        if (!address.contains(":")) {
            return address;
        }

        try {
            // The brackets accept only a literal IPv6, so the text never goes to the DNS.
            InetAddress parsed = InetAddress.getByName("[" + address + "]");
            return parsed instanceof Inet6Address
                ? HexFormat.of().formatHex(Arrays.copyOf(parsed.getAddress(), IPV6_NETWORK_BYTES)) + "/64"
                // IPv4 mapped in IPv6.
                : parsed.getHostAddress();
        } catch (UnknownHostException exception) {
            return address;
        }
    }

    private ConsumptionProbe consume(String clientKey) {
        var probe = new ConsumptionProbe[1];
        // Consuming inside compute keeps the cleanup from removing the bucket between the lookup and the consumption.
        buckets.compute(clientKey, (key, existing) -> {
            Bucket bucket = existing == null ? newBucket() : existing;
            probe[0] = bucket.tryConsumeAndReturnRemaining(1);
            return bucket;
        });
        return probe[0];
    }

    private void removeFullBucketsPeriodically() {
        long now = timeMeter.currentTimeNanos();
        long last = lastCleanup.get();

        if (now - last >= cleanupIntervalNanos && lastCleanup.compareAndSet(last, now)) {
            removeFullBuckets();
        }
    }

    /** A full bucket is equivalent to a new one, so removing it never gives quota back early. */
    void removeFullBuckets() {
        // Not removeIf: it could check a bucket, lose the race to a request and still remove it.
        buckets.keySet().forEach(clientKey -> buckets.computeIfPresent(clientKey,
            (key, bucket) -> bucket.getAvailableTokens() >= limit.getCapacity() ? null : bucket));
    }

    int trackedClients() {
        return buckets.size();
    }

    private Bucket newBucket() {
        return Bucket.builder()
            .addLimit(limit)
            .withCustomTimePrecision(timeMeter)
            .build();
    }
}
