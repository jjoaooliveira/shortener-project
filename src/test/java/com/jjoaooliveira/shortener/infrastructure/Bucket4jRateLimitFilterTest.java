package com.jjoaooliveira.shortener.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import io.github.bucket4j.TimeMeter;
import jakarta.servlet.FilterChain;

class Bucket4jRateLimitFilterTest {
    private static final RateLimitProperties DEFAULTS = new RateLimitProperties(50, Duration.ofMinutes(1));

    private final ManualClock clock = new ManualClock();

    @Test
    void shouldRejectThe51stRequestFromTheSameIp() throws Exception {
        Bucket4jRateLimitFilter filter = new Bucket4jRateLimitFilter(DEFAULTS, clock);
        AtomicInteger passedRequests = new AtomicInteger();
        FilterChain chain = (request, response) -> passedRequests.incrementAndGet();

        for (int i = 0; i < 50; i++) {
            String method = i % 2 == 0 ? "GET" : "POST";
            String path = i % 2 == 0 ? "/" : "/api/resources";
            var response = performRequest(filter, "192.0.2.1", method, path, chain);
            assertThat(response.getStatus()).isEqualTo(200);
        }

        var limitedResponse = performRequest(filter, "192.0.2.1", "DELETE", "/api/resources/1", chain);

        assertThat(passedRequests).hasValue(50);
        assertThat(limitedResponse.getStatus()).isEqualTo(429);
        assertThat(limitedResponse.getHeader("Retry-After")).isEqualTo("2");
    }

    @Test
    void shouldTrackEachIpSeparately() throws Exception {
        Bucket4jRateLimitFilter filter = new Bucket4jRateLimitFilter(DEFAULTS, clock);
        AtomicInteger passedRequests = new AtomicInteger();
        FilterChain chain = (request, response) -> passedRequests.incrementAndGet();

        for (int i = 0; i < 50; i++) {
            performRequest(filter, "192.0.2.1", chain);
        }

        var responseForAnotherIp = performRequest(filter, "192.0.2.2", chain);

        assertThat(responseForAnotherIp.getStatus()).isEqualTo(200);
        assertThat(passedRequests).hasValue(51);
    }

    @Test
    void shouldShareTheLimitInsideAnIpv6Network() throws Exception {
        // Arrange
        var filter = new Bucket4jRateLimitFilter(new RateLimitProperties(2, Duration.ofMinutes(1)), clock);

        // Act and Assert: the same /64, in different notations.
        assertThat(countAllowed(filter, "2001:db8:0:1::1", 1)).isEqualTo(1);
        assertThat(countAllowed(filter, "2001:DB8:0:1:aaaa:bbbb:cccc:dddd", 1)).isEqualTo(1);
        assertThat(countAllowed(filter, "2001:db8:0:1:0:0:0:2", 1)).isZero();
        assertThat(filter.trackedClients()).isEqualTo(1);
        assertThat(countAllowed(filter, "2001:db8:0:2::1", 1)).isEqualTo(1);
    }

    @Test
    void shouldTrackEachIpv4MappedInIpv6Separately() throws Exception {
        // Arrange
        var filter = new Bucket4jRateLimitFilter(new RateLimitProperties(1, Duration.ofMinutes(1)), clock);

        // Act and Assert: all of them share the first 64 bits.
        assertThat(countAllowed(filter, "::ffff:192.0.2.1", 1)).isEqualTo(1);
        assertThat(countAllowed(filter, "::ffff:192.0.2.2", 1)).isEqualTo(1);
        assertThat(countAllowed(filter, "192.0.2.1", 1)).isZero();
    }

    @Test
    void shouldLimitAnAddressItCannotParse() throws Exception {
        // Arrange
        var filter = new Bucket4jRateLimitFilter(new RateLimitProperties(1, Duration.ofMinutes(1)), clock);

        // Act and Assert
        assertThat(countAllowed(filter, "not:an:address", 2)).isEqualTo(1);
        assertThat(countAllowed(filter, "fe80::1%any", 2)).isEqualTo(1);
    }

    @Test
    void shouldApplyConfiguredLimit() throws Exception {
        // Arrange
        var filter = new Bucket4jRateLimitFilter(new RateLimitProperties(2, Duration.ofSeconds(20)), clock);

        // Act and Assert
        assertThat(countAllowed(filter, "192.0.2.1", 3)).isEqualTo(2);
        clock.advance(Duration.ofSeconds(10));
        assertThat(countAllowed(filter, "192.0.2.1", 3)).isEqualTo(1);
    }

    @Test
    void shouldRemoveIdleBucketsOnceTheyAreFull() throws Exception {
        // Arrange
        var filter = new Bucket4jRateLimitFilter(DEFAULTS, clock);
        for (int i = 0; i < 100; i++) {
            countAllowed(filter, "198.51.100." + i, 1);
        }
        assertThat(filter.trackedClients()).isEqualTo(100);

        // Act
        clock.advance(Duration.ofMinutes(1));
        countAllowed(filter, "192.0.2.1", 1);

        // Assert
        assertThat(filter.trackedClients()).isEqualTo(1);
    }

    @Test
    void shouldNotGiveQuotaBackEarlyWhenCleaningUp() throws Exception {
        // Arrange
        var filter = new Bucket4jRateLimitFilter(DEFAULTS, clock);
        clock.advance(Duration.ofSeconds(30));
        assertThat(countAllowed(filter, "192.0.2.1", 51)).isEqualTo(50);

        // Act: another client triggers the cleanup when the bucket is only half full.
        clock.advance(Duration.ofSeconds(30));
        countAllowed(filter, "192.0.2.2", 1);

        // Assert
        assertThat(filter.trackedClients()).isEqualTo(2);
        assertThat(countAllowed(filter, "192.0.2.1", 50)).isEqualTo(25);
    }

    @Test
    void shouldNotExceedLimitWhenCleanupRunsDuringRequests() throws Exception {
        // Arrange: with the clock stopped, each client is entitled to exactly one request.
        int clients = 20_000;
        var filter = new Bucket4jRateLimitFilter(new RateLimitProperties(1, Duration.ofMinutes(1)), clock);
        var allowed = new AtomicInteger();
        var finished = new AtomicBoolean();
        var barrier = new CyclicBarrier(2);
        Runnable requests = () -> {
            try {
                barrier.await();
                for (int i = 0; i < clients; i++) {
                    allowed.addAndGet(countAllowed(filter, "client-" + i, 1));
                }
            } catch (Exception exception) {
                throw new IllegalStateException(exception);
            }
        };

        // Act
        var cleanup = CompletableFuture.runAsync(() -> {
            while (!finished.get()) {
                filter.removeFullBuckets();
            }
        }, command -> new Thread(command).start());
        try {
            CompletableFuture.allOf(
                CompletableFuture.runAsync(requests, command -> new Thread(command).start()),
                CompletableFuture.runAsync(requests, command -> new Thread(command).start())
            ).join();
        } finally {
            finished.set(true);
        }
        cleanup.join();

        // Assert
        assertThat(allowed).hasValue(clients);
        assertThat(filter.trackedClients()).isEqualTo(clients);
    }

    private int countAllowed(Bucket4jRateLimitFilter filter, String remoteAddress, int requests) throws Exception {
        var allowed = new AtomicInteger();
        for (int i = 0; i < requests; i++) {
            performRequest(filter, remoteAddress, (request, response) -> allowed.incrementAndGet());
        }
        return allowed.get();
    }

    private MockHttpServletResponse performRequest(
        Bucket4jRateLimitFilter filter,
        String remoteAddress,
        FilterChain chain
    ) throws Exception {
        return performRequest(filter, remoteAddress, "GET", "/", chain);
    }

    private MockHttpServletResponse performRequest(
        Bucket4jRateLimitFilter filter,
        String remoteAddress,
        String method,
        String path,
        FilterChain chain
    ) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest(method, path);
        request.setRemoteAddr(remoteAddress);
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilterInternal(request, response, chain);
        return response;
    }

    private static class ManualClock implements TimeMeter {
        private final AtomicLong nanos = new AtomicLong();

        void advance(Duration duration) {
            nanos.addAndGet(duration.toNanos());
        }

        @Override
        public long currentTimeNanos() {
            return nanos.get();
        }

        @Override
        public boolean isWallClockBased() {
            return false;
        }
    }
}
