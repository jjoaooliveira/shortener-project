package com.jjoaooliveira.shortener.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.env.StandardEnvironment;

/** Reads the real application-prod.yaml, so its placeholders are covered too. */
class RequiredProductionSettingsTest {
    private static final String[] VARIABLES = {
        "DB_URL=jdbc:postgresql://db.example/shortener",
        "DB_USERNAME=shortener",
        "DB_PASSWORD=secret",
        "SPRING_DATA_REDIS_HOST=redis.example",
        "JWT_ISSUER_URI=https://id.example/realms/shortener",
        "SHORTENER_BASEURL=https://sho.rt"
    };

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
        // The variables of the machine that runs the tests would hide the missing ones.
        .withInitializer(context -> context.getEnvironment().getPropertySources()
            .remove(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME))
        .withInitializer(new ConfigDataApplicationContextInitializer())
        .withUserConfiguration(RequiredProductionSettings.class);

    private final ApplicationContextRunner production = contextRunner
        .withPropertyValues("spring.profiles.active=prod");

    @Test
    void shouldStartWithEveryVariable() {
        // Act and Assert
        production.withPropertyValues(VARIABLES).run(context -> assertThat(context)
            .hasNotFailed()
            .hasSingleBean(RequiredProductionSettings.class));
    }

    @Test
    void shouldNotRequireVariablesOutsideProduction() {
        // Act and Assert
        contextRunner.run(context -> assertThat(context)
            .hasNotFailed()
            .doesNotHaveBean(RequiredProductionSettings.class));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "DB_URL", "DB_USERNAME", "DB_PASSWORD", "SPRING_DATA_REDIS_HOST", "JWT_ISSUER_URI", "SHORTENER_BASEURL"
    })
    void shouldNotStartWithMissingOrEmptyVariable(String variable) {
        // Arrange
        var others = production.withPropertyValues(Arrays.stream(VARIABLES)
            .filter(value -> !value.startsWith(variable + "="))
            .toArray(String[]::new));

        // Act and Assert
        others.run(context -> assertThat(context.getStartupFailure())
            .hasStackTraceContaining("Could not resolve placeholder '" + variable + "'"));
        others.withPropertyValues(variable + "= ").run(context -> assertThat(context.getStartupFailure())
            .hasStackTraceContaining(variable + " is empty"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"http://sho.rt", "http://localhost:8080", "sho.rt"})
    void shouldNotStartWithoutHttpsInTheBaseUrl(String baseUrl) {
        // Act and Assert
        production.withPropertyValues(VARIABLES).withPropertyValues("SHORTENER_BASEURL=" + baseUrl)
            .run(context -> assertThat(context.getStartupFailure())
                .hasStackTraceContaining("SHORTENER_BASEURL must use https"));
    }

    @Test
    void shouldNotStartWithoutHttpsInTheIssuer() {
        // Act and Assert
        production.withPropertyValues(VARIABLES).withPropertyValues("JWT_ISSUER_URI=http://id.example/realms/shortener")
            .run(context -> assertThat(context.getStartupFailure())
                .hasStackTraceContaining("JWT_ISSUER_URI must use https"));
    }

    @Test
    void shouldNotStartWithTheOpenApiContract() {
        // Act and Assert
        contextRunner.withPropertyValues(VARIABLES).withPropertyValues("spring.profiles.active=prod,dev")
            .run(context -> assertThat(context.getStartupFailure())
                .hasStackTraceContaining("OpenAPI contract cannot be published"));
    }
}
