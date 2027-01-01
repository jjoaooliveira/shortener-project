package com.jjoaooliveira.shortener.resource.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import com.jjoaooliveira.shortener.shared.InvalidValueException;

class ResourceOptionsTest {
    private static final Instant NOW = Instant.parse("2026-01-01T10:15:30Z");

    private final Resource resource =
        ResourceFactory.makeResource("Ab12Cd34", "https://example.com", NOW, "customer-123");

    @ParameterizedTest
    @ValueSource(strings = {"abc", "Black-Friday_2026", "api2", "---", "12345678901234567890123456789012345678901234567890"})
    void shouldAcceptAlias(String alias) {
        assertThat(withAlias(alias).getCode()).isEqualTo(alias);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {
        "ab", "with space", "a/b", "promoção", "a.b", "a%20b", "abc\n", " abc",
        "123456789012345678901234567890123456789012345678901"
    })
    void shouldRejectInvalidAlias(String alias) {
        InvalidValueException exception = assertThrows(InvalidValueException.class, () -> withAlias(alias));

        assertThat(exception.getField()).contains("alias");
        assertThat(exception.getMessage()).startsWith("Alias must have");
    }

    @ParameterizedTest
    @ValueSource(strings = {"api", "API", "app", "Actuator", "error", "LOGIN"})
    void shouldRejectReservedAliasInAnyCase(String alias) {
        InvalidValueException exception = assertThrows(InvalidValueException.class, () -> withAlias(alias));

        assertThat(exception.getMessage()).isEqualTo("Alias is reserved");
    }

    @Test
    void shouldSetAndRemoveTitle() {
        resource.updateTitle("  My title ");
        assertThat(resource.getTitle()).isEqualTo("My title");

        resource.updateTitle(" ");
        assertThat(resource.getTitle()).isNull();
    }

    @Test
    void shouldRejectInvalidTitle() {
        resource.updateTitle("a".repeat(120));

        assertThrows(InvalidValueException.class, () -> resource.updateTitle("a".repeat(121)));
        assertThrows(InvalidValueException.class, () -> resource.updateTitle("a\0b"));
        assertThrows(InvalidValueException.class, () -> resource.updateTitle("a\nb"));
        assertThat(resource.getTitle()).hasSize(120);
    }

    @Test
    void shouldExpireAtTheExactInstant() {
        Instant expiresAt = NOW.plusSeconds(60);
        assertThat(resource.isExpired(NOW)).isFalse();

        resource.updateExpiresAt(expiresAt, NOW);

        assertThat(resource.isExpired(expiresAt.minusMillis(1))).isFalse();
        assertThat(resource.isExpired(expiresAt)).isTrue();

        resource.updateExpiresAt(null, NOW);
        assertThat(resource.isExpired(expiresAt)).isFalse();
    }

    @Test
    void shouldRejectExpirationOutsideTheAcceptedRange() {
        assertThrows(InvalidValueException.class, () -> resource.updateExpiresAt(NOW, NOW));
        assertThrows(InvalidValueException.class, () -> resource.updateExpiresAt(NOW.minusSeconds(1), NOW));
        assertThrows(InvalidValueException.class, () -> resource.updateExpiresAt(Instant.MAX, NOW));
    }

    private static Resource withAlias(String alias) {
        return ResourceFactory.makeResourceWithAlias(alias, "https://example.com", NOW, "customer-123");
    }
}
