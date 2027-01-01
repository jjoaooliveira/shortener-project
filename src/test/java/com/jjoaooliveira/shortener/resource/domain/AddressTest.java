package com.jjoaooliveira.shortener.resource.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import com.jjoaooliveira.shortener.shared.InvalidValueException;

class AddressTest {
    private static final String PREFIX = "https://example.com/";

    @ParameterizedTest
    @ValueSource(strings = {
        "http://example.com",
        "https://www.example.com/a/b?foo=bar&baz=123#section",
        "HTTPS://EXAMPLE.COM/PATH",
        "Http://localhost:8080/x",
        "http://127.0.0.1",
        "http://[::1]:8080/",
        "https://example.com/a%20b"
    })
    void shouldAcceptAbsoluteHttpUrls(String value) {
        assertThat(Address.of(value).value()).isEqualTo(value);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "javascript:alert(1)",
        "JAVASCRIPT://example.com/%0Aalert(1)",
        "data:text/html,<h1>x</h1>",
        "data:text/plain,abc",
        "ftp://example.com/file",
        "file:///etc/passwd",
        "mailto:user@example.com",
        "/relative/path",
        "example.com",
        "//example.com/path",
        "not a url",
        "http://",
        "http:///path",
        "http:example.com",
        "https://exa mple.com",
        "https://example.com/a b",
        " https://example.com",
        "https://example.com ",
        "https://example.com/\r\nSet-Cookie:x"
    })
    void shouldRejectValuesThatAreNotAbsoluteHttpUrls(String value) {
        InvalidValueException exception = assertThrows(InvalidValueException.class, () -> Address.of(value));

        assertThat(exception.getMessage()).isEqualTo("Address value is not an absolute http or https URL");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = "   ")
    void shouldRejectNullOrBlank(String value) {
        InvalidValueException exception = assertThrows(InvalidValueException.class, () -> Address.of(value));

        assertThat(exception.getMessage()).isEqualTo("Address value is null or blank");
    }

    @Test
    void shouldAcceptAddressWithMaximumLength() {
        String value = PREFIX + "a".repeat(2048 - PREFIX.length());

        assertThat(Address.of(value).value()).hasSize(2048);
    }

    @Test
    void shouldRejectAddressLongerThanMaximum() {
        String value = PREFIX + "a".repeat(2049 - PREFIX.length());

        InvalidValueException exception = assertThrows(InvalidValueException.class, () -> Address.of(value));

        assertThat(exception.getMessage()).isEqualTo("Address value is longer than 2048 characters");
    }

    @Test
    void shouldCountEncodedLengthBecauseTheRedirectSendsIt() {
        String value = PREFIX + "ã".repeat(400);

        InvalidValueException exception = assertThrows(InvalidValueException.class, () -> Address.of(value));

        assertThat(exception.getMessage()).isEqualTo("Address value is longer than 2048 characters");
        assertThat(exception.getField()).contains("address");
    }

    @Test
    void shouldValidateAddressOnCreationAndUpdate() {
        Resource resource = ResourceFactory.makeResource("Ab12Cd34", PREFIX, Instant.now(), "customer-123");

        assertThrows(InvalidValueException.class,
            () -> ResourceFactory.makeResource("Ab12Cd34", "javascript:alert(1)", Instant.now(), "customer-123"));
        assertThrows(InvalidValueException.class, () -> resource.updateAddress("not a url"));
        assertThat(resource.getAddress()).isEqualTo(PREFIX);
    }

    @Test
    void shouldStillBuildStoredValuesThatBreakTheNewRules() {
        assertThat(new Address("not a url").value()).isEqualTo("not a url");
    }

    @Test
    void shouldTellWhetherStoredAddressIsRedirectable() {
        assertThat(resourceStoredWith("https://example.com/a").hasRedirectableAddress()).isTrue();
        assertThat(resourceStoredWith("javascript:alert(1)").hasRedirectableAddress()).isFalse();
        assertThat(resourceStoredWith("not a url").hasRedirectableAddress()).isFalse();
    }

    private static Resource resourceStoredWith(String address) {
        return new Resource(new Code("Ab12Cd34"), new Address(address), Instant.now(), "customer-123");
    }
}
