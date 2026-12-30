package com.jjoaooliveira.shortener.resource.controller;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

class ShortLinkPropertiesTest {
    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
        .withUserConfiguration(ShortLinkConfiguration.class);

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(ShortLinkProperties.class)
    static class ShortLinkConfiguration {
    }

    @Test
    void shouldUseDefault() {
        contextRunner.run(context -> assertThat(shortUrl(context.getBean(ShortLinkProperties.class)))
            .isEqualTo("http://localhost:8080/Ab12Cd34"));
    }

    @Test
    void shouldUseDefaultForBlankBaseUrl() {
        contextRunner
            .withPropertyValues("shortener.base-url=")
            .run(context -> assertThat(shortUrl(context.getBean(ShortLinkProperties.class)))
                .isEqualTo("http://localhost:8080/Ab12Cd34"));
    }

    @ParameterizedTest
    @CsvSource({
        "https://sho.rt, https://sho.rt/Ab12Cd34",
        "https://sho.rt/, https://sho.rt/Ab12Cd34",
        "https://sho.rt//, https://sho.rt/Ab12Cd34",
        "HTTPS://sho.rt:8443, HTTPS://sho.rt:8443/Ab12Cd34",
        "http://[::1]:8080, http://[::1]:8080/Ab12Cd34",
        "https://example.com/s/, https://example.com/s/Ab12Cd34"
    })
    void shouldBuildShortUrlFromConfiguredBase(String baseUrl, String expected) {
        contextRunner
            .withPropertyValues("shortener.base-url=" + baseUrl)
            .run(context -> assertThat(shortUrl(context.getBean(ShortLinkProperties.class))).isEqualTo(expected));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "sho.rt", "/relative", "//sho.rt", "ftp://sho.rt", "javascript:alert(1)", "http:///path", "https:sho.rt",
        "https://sho.rt?a=b", "https://sho.rt?", "https://sho.rt/#top", "https://sho.rt/#", "https://sho rt"
    })
    void shouldNotStartWithInvalidBaseUrl(String baseUrl) {
        contextRunner
            .withPropertyValues("shortener.base-url=" + baseUrl)
            .run(context -> assertThat(context).hasFailed());
    }

    private static String shortUrl(ShortLinkProperties properties) {
        return properties.shortUrl("Ab12Cd34");
    }
}
