package com.jjoaooliveira.shortener.resource.usecase;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;

import org.junit.jupiter.api.Test;

class ResourceAccessedTest {

    @Test
    void shouldCutHeadersAndKeepThemOutOfTheText() {
        // Act
        var access = new ResourceAccessed(1L, Instant.EPOCH, "r".repeat(5000), "u".repeat(5000));

        // Assert
        assertThat(access.referrer()).hasSize(ResourceAccessed.MAX_HEADER_LENGTH);
        assertThat(access.userAgent()).hasSize(ResourceAccessed.MAX_HEADER_LENGTH);
        assertThat(access.toString()).doesNotContain("rrr", "uuu");
        assertThat(new ResourceAccessed(1L, Instant.EPOCH, null, null).referrer()).isNull();
    }
}
