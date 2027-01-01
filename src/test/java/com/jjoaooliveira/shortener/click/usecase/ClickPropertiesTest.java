package com.jjoaooliveira.shortener.click.usecase;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

class ClickPropertiesTest {
    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
        .withUserConfiguration(ClickConfiguration.class);

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(ClickProperties.class)
    static class ClickConfiguration {
    }

    @Test
    void shouldKeepTheLongestPeriodOfTheStatisticsByDefault() {
        contextRunner.run(context -> assertThat(context.getBean(ClickProperties.class).retention())
            .isEqualTo(Duration.ofDays(400))
            .isGreaterThan(Duration.ofDays(367)));
    }

    @Test
    void shouldBindConfiguredValue() {
        contextRunner
            .withPropertyValues("shortener.clicks.retention=90d")
            .run(context -> assertThat(context.getBean(ClickProperties.class).retention())
                .isEqualTo(Duration.ofDays(90)));
    }

    // Without a unit the value is in milliseconds, and every click would be deleted.
    @ParameterizedTest
    @ValueSource(strings = {"400", "0d", "-1d", "23h", "forever"})
    void shouldNotStartWithInvalidValue(String retention) {
        contextRunner
            .withPropertyValues("shortener.clicks.retention=" + retention)
            .run(context -> assertThat(context).hasFailed());
    }
}
