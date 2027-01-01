package com.jjoaooliveira.shortener.click.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class ReferrerTest {
    private static final String OWN_HOST = "www.sho.rt";

    @ParameterizedTest
    @CsvSource({
        "https://www.Google.com/search?q=secret, google.com",
        "HTTP://news.example.com:8080, news.example.com",
        "https://user:password@example.com/a, example.com",
        "https://example.com./, example.com",
        "https://example.com?a=|b c, example.com",
        "https://example.com/%4, example.com",
        "https://example.com#top, example.com",
        "http://[::1]/a, [::1]",
        "https://notsho.rt/, notsho.rt"
    })
    void shouldKeepOnlyTheHost(String header, String host) {
        // Act and Assert
        assertThat(Referrer.parse(header, OWN_HOST).host()).isEqualTo(host);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {
        "", " ", "example.com", "about:blank", "android-app://com.google.android.gm/", "ftp://example.com/", "https://",
        "https:///path", "http://exa mple.com/", "http://a\0b.com/", "://example.com", "https://sho.rt/abc",
        "http://WWW.SHO.RT:8080"
    })
    void shouldHaveNoHostWhenInvalidOrOwn(String header) {
        // Act and Assert
        assertThat(Referrer.parse(header, OWN_HOST).host()).isNull();
    }

    @Test
    void shouldLimitTheLengthOfTheHost() {
        // Arrange
        String longest = "a.".repeat(125) + "com";

        // Act and Assert
        assertThat(longest).hasSize(Referrer.MAX_LENGTH);
        assertThat(Referrer.parse("https://" + longest, OWN_HOST).host()).isEqualTo(longest);
        assertThat(Referrer.parse("https://b" + longest, OWN_HOST).host()).isNull();
    }
}
