package com.jjoaooliveira.shortener.infrastructure;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ResourcePageRedisSerializerTest {

    @Test
    void shouldReadPageStoredBeforeTheOptionalFieldsExisted() {
        // Arrange
        String stored = """
            {"content":[{"id":1,"code":"Ab12Cd34","address":"https://example.com","createdAt":"2026-01-01T10:15:30Z"}],
             "number":0,"size":10,"total":1,"sort":[]}
            """;

        // Act
        var page = new ResourcePageRedisSerializer().deserialize(stored.getBytes(UTF_8));

        // Assert
        assertThat(page.getContent()).singleElement()
            .satisfies(resource -> assertThat(resource.blocked()).isFalse());
    }
}
