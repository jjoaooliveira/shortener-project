package com.jjoaooliveira.shortener.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

class RateLimitPropertiesTest {
    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
        .withUserConfiguration(RateLimitConfiguration.class);

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(RateLimitProperties.class)
    @Import(Bucket4jRateLimitFilter.class)
    static class RateLimitConfiguration {
    }

    @Test
    void shouldUseDefaults() {
        contextRunner.run(context -> assertThat(context.getBean(RateLimitProperties.class))
            .isEqualTo(new RateLimitProperties(50, Duration.ofMinutes(1))));
    }

    @Test
    void shouldBindConfiguredValues() {
        contextRunner
            .withPropertyValues("shortener.rate-limit.capacity=10", "shortener.rate-limit.period=30s")
            .run(context -> assertThat(context.getBean(RateLimitProperties.class))
                .isEqualTo(new RateLimitProperties(10, Duration.ofSeconds(30))));
    }

    @Test
    void shouldUseDefaultForBlankPeriod() {
        contextRunner
            .withPropertyValues("shortener.rate-limit.period=")
            .run(context -> assertThat(context.getBean(RateLimitProperties.class))
                .isEqualTo(new RateLimitProperties(50, Duration.ofMinutes(1))));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "capacity=0",
        "capacity=-1",
        "capacity=",
        "period=0s",
        "period=-1m",
        // Without a unit the value is in milliseconds.
        "period=60",
        // More than one token per nanosecond, which Bucket4j does not support.
        "capacity=9223372036854775807"
    })
    void shouldNotStartWithInvalidValue(String property) {
        contextRunner
            .withPropertyValues("shortener.rate-limit." + property)
            .run(context -> assertThat(context).hasFailed());
    }
}
