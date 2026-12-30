package com.jjoaooliveira.shortener.security;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.security.oauth2.server.resource.autoconfigure.OAuth2ResourceServerProperties;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

/** Reads the real application.yaml, so the JWT_AUDIENCE placeholder is covered too. */
class RequiredJwtAudienceTest {
    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
        .withInitializer(new ConfigDataApplicationContextInitializer())
        .withPropertyValues("JWT_ISSUER_URI=http://localhost/test-issuer")
        .withUserConfiguration(TestConfiguration.class);

    @Test
    void shouldStartWithDefaultAudience() {
        // Act and Assert
        contextRunner.run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context.getBean(OAuth2ResourceServerProperties.class).getJwt().getAudiences())
                .containsExactly("shortener-api");
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", ","})
    void shouldNotStartWithEmptyAudience(String audience) {
        // Act and Assert
        contextRunner.withPropertyValues("JWT_AUDIENCE=" + audience).run(context -> {
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure()).hasRootCauseInstanceOf(IllegalStateException.class)
                .hasStackTraceContaining("JWT audience is empty");
        });
    }

    @Configuration
    @EnableConfigurationProperties(OAuth2ResourceServerProperties.class)
    @Import(RequiredJwtAudience.class)
    static class TestConfiguration {
    }
}
