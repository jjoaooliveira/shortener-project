package com.jjoaooliveira.shortener.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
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
            String path = i % 2 == 0 ? "/" : "/resources";
            var response = performRequest(filter, "192.0.2.1", method, path, chain);
            assertThat(response.getStatus()).isEqualTo(200);
        }

        var limitedResponse = performRequest(filter, "192.0.2.1", "DELETE", "/resources/1", chain);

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
    void shouldApplyConfiguredLimit() throws Exception {
        // Arrange
        var filter = new Bucket4jRateLimitFilter(new RateLimitProperties(2, Duration.ofSeconds(20)), clock);

        // Act and Assert
        assertThat(countAllowed(filter, "192.0.2.1", 3)).isEqualTo(2);
        clock.advance(Duration.ofSeconds(10));
        assertThat(countAllowed(filter, "192.0.2.1", 3)).isEqualTo(1);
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
